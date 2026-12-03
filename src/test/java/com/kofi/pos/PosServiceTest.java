package com.kofi.pos;

import com.kofi.pos.data.PosRepository;
import com.kofi.pos.data.SqlitePosRepository;
import com.kofi.pos.data.StoreData;
import com.kofi.pos.model.CashSession;
import com.kofi.pos.model.Product;
import com.kofi.pos.model.ProductPerformance;
import com.kofi.pos.model.Role;
import com.kofi.pos.model.Sale;
import com.kofi.pos.service.PosService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Runs the business rules against a real SQLite database in a temporary folder. */
class PosServiceTest {
    @TempDir Path folder;

    private final TickingClock clock = new TickingClock();
    private FailingRepository repository;
    private PosService service;

    @BeforeEach
    void signInAsOwner() throws IOException {
        repository = new FailingRepository(new SqlitePosRepository(folder));
        service = new PosService(repository, clock);
        assertTrue(service.authenticate("admin", "admin123"));
    }

    @Test
    void discountIsSharedAndProfitUsesTheCostAtSaleTime() throws IOException {
        service.addToCart("COF-SPL-H08");   // sells 90, costs 45
        service.addToCart("FOD-FRF");       // sells 80, costs 30
        service.addToCart("FOD-FRF");
        service.checkout("admin", money("10"), money("500"));
        service.saveProduct("FOD-FRF", "FOD-FRF", "French Fries", "Food", "", 0, "order", money("70"), money("80"), 10);

        LocalDate day = LocalDate.now(clock);
        List<ProductPerformance> best = service.bestSellers(day, day);
        assertEquals("FOD-FRF", best.get(0).sku());
        BigDecimal net = best.stream().map(ProductPerformance::netSales).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal profit = best.stream().map(ProductPerformance::profit).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(money("240.00"), net);      // 250 less the 10 discount
        assertEquals(money("135.00"), profit);   // 240 less the original costs 45 + 60
    }

    @Test
    void closedShiftStaysFrozenAndLaterVoidIsRefundedFromTheNextOne() throws IOException {
        service.openDrawer(money("500"));
        service.addToCart("FOD-FRF");
        Sale sale = service.checkout("admin", money("0"), money("100"));
        CashSession first = service.closeDrawer(money("570"));
        assertEquals(money("580.00"), first.expectedCash());
        assertEquals(money("-10.00"), first.difference());

        service.openDrawer(money("200"));
        service.voidSale(sale.receiptNo(), "Wrong order");
        CashSession second = service.closeDrawer(money("120"));
        assertEquals(money("120.00"), second.expectedCash());
        assertEquals(money("580.00"), service.cashSessions().get(1).expectedCash());
    }

    @Test
    void voidWithinTheSameShiftIsNotRefundedTwice() throws IOException {
        service.openDrawer(money("100"));
        service.addToCart("FOD-FRF");
        Sale sale = service.checkout("admin", money("0"), money("80"));
        service.voidSale(sale.receiptNo(), "Mistake");
        assertEquals(money("100.00"), service.closeDrawer(money("100")).expectedCash());
    }

    @Test
    void cashierCannotDoOwnerActions() throws IOException {
        service.addUser("ana", "secret1", Role.CASHIER);
        service.signOut();
        assertTrue(service.authenticate("ANA", "secret1"));

        assertThrows(IllegalArgumentException.class, () -> service.deleteProduct("FOD-FRF"));
        assertThrows(IllegalArgumentException.class, () -> service.resetToDefaults());
        assertThrows(IllegalArgumentException.class, () -> service.addUser("bo", "secret1", Role.OWNER));
        assertThrows(IllegalArgumentException.class, () -> service.backup(folder.resolve("x.db")));
        service.openDrawer(money("0"));
        service.changeOwnPassword("secret1", "secret2");
        service.signOut();
        assertFalse(service.authenticate("ana", "secret1"));
        assertTrue(service.authenticate("ana", "secret2"));
    }

    @Test
    void ownerCannotRemoveThemselfAndShortPasswordsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.removeUser("admin"));
        assertThrows(IllegalArgumentException.class, () -> service.changeOwnPassword("admin123", "12345"));
    }

    @Test
    void failedSaveKeepsTheCartAndRecordsNothing() throws IOException {
        service.addToCart("FOD-FRF");
        repository.fail = true;
        assertThrows(IOException.class, () -> service.checkout("admin", money("0"), money("80")));
        assertEquals(1, service.cart().size());
        assertTrue(service.sortSalesByDate().isEmpty());
        assertEquals(50, service.findProduct("FOD-FRF").qtyOnHand());
        assertTrue(service.movements().isEmpty());
        repository.fail = false;
        service.checkout("admin", money("0"), money("80"));
        assertEquals(49, service.findProduct("FOD-FRF").qtyOnHand());
    }

    @Test
    void backupRestoresRecordsAndRejectsOtherFiles() throws IOException {
        Path copy = folder.resolve("backup.db");
        service.backup(copy);
        service.backup(copy); // Overwriting an older backup works.
        service.addToCart("FOD-FRF");
        service.checkout("admin", money("0"), money("80"));

        Path junk = Files.writeString(folder.resolve("junk.db"), "not a database");
        assertThrows(IOException.class, () -> service.restore(junk));
        assertThrows(IOException.class, () -> service.backup(folder.resolve("kofi-pos.db")));
        assertEquals(1, service.sortSalesByDate().size());

        service.restore(copy);
        assertTrue(service.sortSalesByDate().isEmpty());
        assertNull(service.currentUser());
        assertTrue(Files.exists(folder.resolve("kofi-pos-before-restore.db")));
        assertTrue(new PosService(new SqlitePosRepository(folder)).sortSalesByDate().isEmpty());
    }

    @Test
    void originalDatabaseIsUpgradedWithoutLosingRecords() throws Exception {
        service.addToCart("FOD-FRF");
        service.checkout("admin", money("0"), money("80"));
        // Turn the database back into the original layout.
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + folder.resolve("kofi-pos.db"));
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE users DROP COLUMN role");
            statement.executeUpdate("ALTER TABLE sale_lines DROP COLUMN unit_cost");
            statement.executeUpdate("DROP TABLE cash_sessions");
            statement.executeUpdate("PRAGMA user_version = 0");
        }
        PosService upgraded = new PosService(new SqlitePosRepository(folder), clock);
        assertTrue(upgraded.authenticate("admin", "admin123"));
        assertTrue(upgraded.isOwner());
        LocalDate day = LocalDate.now(clock);
        ProductPerformance old = upgraded.bestSellers(day, day).get(0);
        assertEquals(1, old.uncostedQuantity());
        assertEquals(money("0.00"), old.profit());
    }

    private static BigDecimal money(String value) { return new BigDecimal(value); }

    /** Moves forward one second on every reading, so events never share a timestamp. */
    private static final class TickingClock extends Clock {
        private Instant now = Instant.parse("2026-11-12T08:00:00Z");
        @Override public Instant instant() { now = now.plus(Duration.ofSeconds(1)); return now; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }

    /** Real storage that can be told to fail on save. */
    private static final class FailingRepository implements PosRepository {
        private final PosRepository real;
        boolean fail;
        FailingRepository(PosRepository real) { this.real = real; }
        @Override public StoreData load() throws IOException { return real.load(); }
        @Override public void save(StoreData data) throws IOException {
            if (fail) throw new IOException("Disk full");
            real.save(data);
        }
        @Override public StoreData resetToDefaults() throws IOException { return real.resetToDefaults(); }
        @Override public List<Product> defaultProducts() throws IOException { return real.defaultProducts(); }
        @Override public void backup(Path target) throws IOException { real.backup(target); }
        @Override public StoreData restore(Path source) throws IOException { return real.restore(source); }
    }
}
