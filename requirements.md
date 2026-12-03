# Requirements Traceability

This file maps every required data structure and algorithm to **where** it lives in the code and **how** the running system uses it. All of it is implemented in this project; nothing here is missing.

Each requirement below has the same parts: **Where** it lives, the **code** itself, **How it was implemented** (a step-by-step walk through that code), **How to use it in the app** (steps you can follow on screen) and **Seen in the UI**.

> Rule from the brief: searching and sorting must be the student's own implementation. `Collections.sort()`, `List.sort()`, `Arrays.binarySearch()` and similar built-ins are **not** used for any of them. The hand-written algorithms are in [`algorithm/`](src/main/java/com/kofi/pos/algorithm/).

| # | Required concept | Required application | Status |
|---|---|---|---|
| 1 | Stack | Store recent activities or transactions | Done |
| 2 | Queue | Manage waiting lists or pending requests | Done |
| 3 | Recursion (recursive sum) | Calculate inventory cost recursively | Done |
| 4 | ArrayList | Store and manage records | Done |
| 5 | Linked List | Organize and manage a collection of records | Done |
| 6 | Linear search | Find matching products and receipts by scanning records | Done |
| 7 | Binary search | Find products by exact SKU in SKU-sorted records | Done |
| 8 | Insertion sort | Order products, sales, and recent activities | Done |
| 9 | Selection sort | Order products by stock and sales by total | Done |

---

## 1. Stack — recent activities or transactions

**Where:** [`PosService.java`](src/main/java/com/kofi/pos/service/PosService.java) line 70 — `Stack<Activity> activities`. Pushes at `checkout`, `voidSale`, `moveStock`; rebuilt by `restoreActivities`; read by `recentActivities`.

```java
private final Stack<Activity> activities = new Stack<>();   // declaration

activities.push(new Activity(now, "Sale completed", receipt + " · " + Money.of(total))); // checkout

public List<Activity> recentActivities() {                  // read newest-first
    ArrayList<Activity> recent = new ArrayList<>();
    for (int i = activities.size() - 1; i >= 0; i--) recent.add(activities.get(i)); // top of stack = last index
    return recent;
}
```

**How it was implemented:**
1. **Choose the structure.** The activity feed must show the newest action first, which is last in, first out, so it is held in a `java.util.Stack<Activity>`. It is a field of `PosService`, so every screen reads the same stack.
2. **Push on every action.** Three service methods end by calling `activities.push(new Activity(time, title, detail))`: `checkout` ("Sale completed" with the receipt and total), `voidSale` ("Sale voided" with the reason) and `moveStock` (the movement type with the product and quantity). Whatever was pushed last sits on top.
3. **Read from the top.** `recentActivities()` copies the stack into a list by counting from the last index down to 0, because the top of a `Stack` is its last index. The newest action therefore comes out first. It returns a copy so a screen cannot change the stack.
4. **Rebuild at startup.** The stack lives in memory only. `restoreActivities()` (called from `applySnapshot` on start and after a reset) turns the saved sales and stock movements into activities, orders them oldest-first with the hand-written insertion sort, keeps the latest 20 and pushes them in that order, so the newest ends on top again.
5. **Show it.** `DashboardView` fills the Overview "Recent activity" table from `recentActivities()`.

**How to use it in the app:**
1. Open **Point of sale**, add a product to the cart, enter *Cash tendered* and press **Complete sale**.
2. Open **Stock** and record a *Stock In* or *Stock Out* movement.
3. Open **Overview**. The **Recent activity** table lists what you just did, newest first, so the last action you made is the top row.
4. Void a sale from **Sales & Receipts** and return to Overview: "Sale voided" is now the top row.

**Seen in the UI:** Overview → "Recent activity" table.

## 2. Queue — waiting list / pending requests

**Where:** [`PosService.java`](src/main/java/com/kofi/pos/service/PosService.java) line 71 — `Queue<RestockAlert> restockQueue = new ArrayDeque<>()`; maintained by `refreshRestockQueue`; exposed by `nextRestockAlert` (`peek`), `restockAlerts`, `pendingRestockCount`.

```java
private final Queue<RestockAlert> restockQueue = new ArrayDeque<>();   // declaration

for (RestockAlert alert : restockQueue) { ... refreshed.add(...); }     // refreshRestockQueue: existing alerts keep their order
for (Product product : products) { ... refreshed.add(...); }            // ...then newly low products join at the back
restockQueue.clear();
restockQueue.addAll(refreshed);

restockQueue.peek();                                                    // nextRestockAlert: look at the front
```

**How it was implemented:**
1. **Choose the structure.** The product that ran low first should be restocked first, which is first in, first out, so the waiting list is a `Queue<RestockAlert>` backed by an `ArrayDeque`. A `RestockAlert` holds the SKU, name, quantity on hand and reorder level.
2. **Keep it current.** `refreshRestockQueue()` runs after every change that can alter stock or a reorder level: `saveProduct`, `deleteProduct`, `checkout`, `voidSale`, `moveStock`, `restoreDefaultStock`, and when data is loaded or reset.
3. **Rebuild in two passes into a new `ArrayDeque`.** Pass 1 walks the old queue front to back and keeps each alert whose product is still active and at or below its reorder level (with fresh numbers), so waiting products keep their place and restocked or deleted ones drop out. Pass 2 walks the products and appends any active product at or below its reorder level that is not already queued (a `HashSet` of SKUs tracks this), so newly low products join at the back. The live queue is then cleared and refilled from the new one.
4. **Read the front.** `nextRestockAlert()` returns `restockQueue.peek()` wrapped in an `Optional` (empty when nothing is waiting). `restockAlerts()` returns a copy in first-in-first-out order and `pendingRestockCount()` returns the size.
5. **Use it.** `DashboardView` lists the alerts. **Receive next restock** is disabled when the queue is empty; otherwise it calls `nextRestockAlert()` and opens the Stock screen with that SKU preselected. When a *Stock In* lifts the product above its reorder level, `moveStock` calls `refreshRestockQueue()` and the product leaves the queue.

**How to use it in the app:**
1. Open **Stock** and record a *Stock Out* that takes a product to its reorder level or below. With the default data (stock 50, reorder level 10) take out 40 or more.
2. Do the same for a second product. Open **Overview**: **Restock queue** lists them in the order they ran low, and the heading shows the count.
3. Press **Receive next restock**. The Stock screen opens with the product at the **front** of the queue preselected. Record a *Stock In* that lifts it above its reorder level.
4. Return to Overview: that product has left the queue and the next one is at the front.

**Seen in the UI:** Overview → "Restock queue".

## 3. Recursion — at least one recursive operation

**Where:** [`RecursiveAlgorithms.sum`](src/main/java/com/kofi/pos/algorithm/RecursiveAlgorithms.java) (line 12) with the recursive helper `sumFrom` (line 20).

```java
// RecursiveAlgorithms
public static <T> BigDecimal sum(List<T> items, Function<T, BigDecimal> amountOf) {
    return sumFrom(items, 0, amountOf);                                // start at the first element
}

private static <T> BigDecimal sumFrom(List<T> items, int index, Function<T, BigDecimal> amountOf) {
    if (index >= items.size()) return BigDecimal.ZERO;                 // base case: nothing left to add
    return amountOf.apply(items.get(index)).add(sumFrom(items, index + 1, amountOf)); // recursive case
}
```

```java
// PosService
public BigDecimal inventoryCostValue() {
    return Money.of(RecursiveAlgorithms.sum(products,
            p -> p.costPrice().multiply(BigDecimal.valueOf(p.qtyOnHand())))); // each product's stock cost
}
```

**How it was implemented:**
1. **Find the self-similar problem.** The total of a list from position *i* is this item's amount plus the total of the list from position *i+1*. That is the same problem on a smaller list, which is what recursion needs.
2. **Write the entry point.** `sum(items, amountOf)` only starts the work: it calls `sumFrom(items, 0, amountOf)`. `amountOf` is a `Function` saying what amount to take from each item, so the same method totals any list of anything.
3. **Write the base case first.** In `sumFrom`, when `index` is past the end of the list there is nothing left to add, so it returns `BigDecimal.ZERO`. Without this the recursion would never stop.
4. **Write the recursive case.** Otherwise it returns the current item's amount plus `sumFrom(..., index + 1, ...)`. Each call waits for the next one until the base case answers, then the amounts add back up the chain.
5. **Apply it.** `PosService.inventoryCostValue()` passes the product list and `p -> costPrice × qtyOnHand`, then rounds the result with `Money.of`. The depth equals the number of products, which is small for a menu.
6. **Show it.** `DashboardView` shows the result as "Inventory at cost" and `ReportsView` as "Current inventory at cost". It is recalculated each time a screen opens, so it reflects the latest stock.

**How to use it in the app:**
1. Open **Overview** and read **Inventory at cost**. This is the recursive total of cost price × quantity for every product.
2. Open **Stock** and record a *Stock Out* of some units.
3. Return to Overview: **Inventory at cost** has dropped by the cost of those units. Reports ▸ **Current inventory at cost** shows the same figure.

**Seen in the UI:** Overview → "Inventory at cost" and Reports → "Current inventory at cost".

## 4. ArrayList — store and manage records

**Where:** [`PosService.java`](src/main/java/com/kofi/pos/service/PosService.java) lines 64–68.

```java
private final ArrayList<Product> products = new ArrayList<>();
private final ArrayList<Sale> sales = new ArrayList<>();
private final ArrayList<SaleLine> saleLines = new ArrayList<>();
private final ArrayList<StockMovement> movements = new ArrayList<>();
private final ArrayList<User> users = new ArrayList<>();
```

**How it was implemented:**
1. **Choose the structure.** Records are loaded once, read often and changed occasionally, and the screens want them in order with fast access by position, which is what an `ArrayList` gives. `PosService` holds one list per record type: products, sales, sale lines, stock movements and users.
2. **Load.** `applySnapshot(...)` clears each list and fills it with `addAll` from the stored snapshot (the CSV files read by `CsvStore`). It runs at startup and after "Reset data to default".
3. **Change in memory.** Records are immutable Java records, so "editing" means putting a new copy in the list. Create: `products.add(...)` (new products start with 0 stock). Update: `products.set(products.indexOf(existing), updatedCopy)`. Delete: `products.remove(product)` when nothing refers to it, otherwise `set` replaces it with an inactive copy (`withActive(false)`) so old receipts stay valid. Sales use `sales.add` and `saleLines.addAll`; voiding replaces the sale with `sales.set`; every stock change appends to `movements`.
4. **Save.** Each of these methods ends with `saveAll()`, which hands a snapshot of the lists to the repository to write the CSV files.
5. **Read.** Methods such as `movements()` and `activeProducts()` return copies, so a screen can never modify the service's own lists.

**How to use it in the app:**
1. Open **Products** and press **New product**, fill in the form and press **Save product**. The record is appended to the list and appears in the table.
2. Select a row, change a value and press **Update product**. The record is replaced in place.
3. Select a row and press **Delete selected** (and confirm). The record is removed, or hidden if it has sales or stock history.
4. Every change is written back to the CSV files, so the data is the same after a restart.

**Seen in the UI:** Products, Stock (movement history), Sales & Receipts tables.

## 5. Linked List — organize and manage a collection of records

**Where:** [`PosService.java`](src/main/java/com/kofi/pos/service/PosService.java) line 69 — `LinkedList<CartLine> cart`; operations in the "cart" section (`addToCart`, `setCartQuantity`, `removeFromCart`, `clearCart`).

```java
private final LinkedList<CartLine> cart = new LinkedList<>();   // declaration

cart.add(new CartLine(product, 1));                              // addToCart: append a new node at the tail
cart.set(i, new CartLine(product, quantity));                    // setCartQuantity: replace a line in place
cart.removeIf(line -> line.product().sku().equalsIgnoreCase(sku)); // removeFromCart: unlink matching nodes
cart.clear();                                                    // clearCart: empty the list
```

**How it was implemented:**
1. **Choose the structure.** Cart lines are appended as the cashier adds items and are often removed from the middle. In a `LinkedList` the tail append is cheap and removing a node only re-links its neighbours, so the cart is a `LinkedList<CartLine>`. A `CartLine` is a product plus a quantity.
2. **Add.** `addToCart(sku)` finds the product with binary search, rejects inactive or out-of-stock items, then walks the list. If a line for that SKU exists it calls `setCartQuantity(sku, quantity + 1)`; otherwise `cart.add(new CartLine(product, 1))` appends a new node at the tail.
3. **Change a quantity.** `setCartQuantity` checks the quantity against stock, finds the line and replaces it with `cart.set(i, new CartLine(product, quantity))` (a `CartLine` is immutable).
4. **Remove.** `removeFromCart` calls `cart.removeIf(...)`, which unlinks every line with that SKU, and `clearCart` calls `cart.clear()`.
5. **Keep it consistent.** After a product is edited, `refreshCartProductRefs()` swaps the fresh `Product` into each line. `checkout` walks the list to build the receipt lines, re-checks stock for each, then clears the cart.
6. **Show it.** `cart()` returns a copy, which the Point of sale screen shows in the "Current sale" table.

**How to use it in the app:**
1. Open **Point of sale** and tap a product (choose a size for drinks). A line is appended to **Current sale**.
2. Tap the same product again: the existing line's quantity goes up instead of a new line appearing.
3. Change the *Qty* box on a line, or press **Remove** on a line in the middle: the other lines keep their order.
4. Press **Clear cart** to empty the list.

**Seen in the UI:** Point of Sale → "Current sale" table.

## 6. Linear search — search for a particular record

**Where:**
- Algorithm: [`SearchAlgorithms.linearSearch`](src/main/java/com/kofi/pos/algorithm/SearchAlgorithms.java) (line 17).
- Used by: `PosService.sale(receipt)` (find a receipt by number, line 513) and `PosService.searchProducts(query)` (scans every product for a name/SKU match, line 273).
- Screens that call it: Point of Sale search box, Stock "Find product", Sales & Receipts and Products filters.

```java
public static <T> int linearSearch(List<T> items, Predicate<T> matches) {
    for (int i = 0; i < items.size(); i++) {       // visit every position in order
        if (matches.test(items.get(i))) return i;  // stop at the first match
    }
    return -1;                                     // no match found
}
```

**How it was implemented:**
1. **Make it generic.** `linearSearch(List<T> items, Predicate<T> matches)` works on any list. The caller supplies the test as a lambda, so the algorithm does not need to know what a record is.
2. **Walk the list.** A `for` loop starts at index 0 and calls `matches.test(...)` on each element. The first element that passes ends the search and its index is returned; if the loop finishes, it returns `-1`.
3. **Use it where order is unknown.** `PosService.sale(receipt)` calls it with `s -> s.receiptNo().equalsIgnoreCase(receipt)`. Sales are stored in time order, not receipt order, so there is nothing to halve and a linear scan is the right tool.
4. **Use it for partial text.** `searchProducts(query)` uses the same scan written inline: it checks every active product and keeps each one whose name or SKU contains the typed text, so it returns all the matches, not just the first.
5. **Show it.** The Point of sale search box (about 250 ms after typing stops), Stock "Find product", the Products filter and the Sales & Receipts search all call these methods.

**How to use it in the app:** type part of a name or SKU (for example `latte` or `CRL`) in the **Point of sale** search box, the **Products** search box, or **Stock ▸ Find product**. The list narrows to every match.

## 7. Binary search — search within sorted records

**Where:**
- Algorithm: [`SearchAlgorithms.binarySearch`](src/main/java/com/kofi/pos/algorithm/SearchAlgorithms.java) (line 32).
- Used by: `PosService.binarySearchBySku` (line 293), which backs `findProduct(sku)` and `skuExists(sku, …)`.

```java
public static <T> int binarySearch(List<T> sortedItems, ToIntFunction<T> compareToKey) {
    int low = 0;
    int high = sortedItems.size() - 1;
    while (low <= high) {
        int mid = low + (high - low) / 2;                            // middle of the remaining range
        int result = compareToKey.applyAsInt(sortedItems.get(mid));  // compare middle with the key
        if (result == 0) return mid;                                 // found
        if (result < 0) low = mid + 1;                               // key is in the right half
        else high = mid - 1;                                         // key is in the left half
    }
    return -1;                                                       // not present
}
```

**How it was implemented:**
1. **Make it generic.** `binarySearch(sortedItems, compareToKey)` takes a function that compares one element with the key and returns negative, zero or positive. The algorithm never needs to know what the key is.
2. **Track a range.** `low` and `high` mark the part of the list that could still hold the key. Each pass looks at `mid = low + (high - low) / 2` (written this way to avoid integer overflow) and compares it with the key.
3. **Halve the range.** Zero means found, so it returns `mid`. A negative result means the middle sorts before the key, so `low = mid + 1`; otherwise `high = mid - 1`. When `low` passes `high` the range is empty and it returns `-1`.
4. **Give it sorted data.** Products are kept in the order they were entered, not SKU order, so `binarySearchBySku(sku)` first sorts a copy by SKU (case-insensitive) with the hand-written insertion sort, then searches it with `p -> p.sku().compareToIgnoreCase(key)`.
5. **Route lookups through it.** `findProduct(sku)` and `skuExists(sku, exceptSku)` call `binarySearchBySku`. That covers adding to the cart, changing a quantity, checkout, stock movements and the duplicate-SKU check on the Products form.

**How to use it in the app:** add a product on the **Point of sale** screen, or type an existing SKU into the **Products** form. The system finds the record by exact SKU with binary search; on the form, a SKU that already exists shows "SKU already exists."

## 8. Sorting algorithms — two implemented

Both are in [`SortAlgorithms.java`](src/main/java/com/kofi/pos/algorithm/SortAlgorithms.java). They take a `Comparator`, work on a copy, and return the sorted copy.

**Insertion sort** — take the next value and slide it left past every larger value until it fits:

```java
public static <T> List<T> insertionSort(List<T> source, Comparator<? super T> order) {
    ArrayList<T> sorted = new ArrayList<>(source);       // sort a copy
    for (int i = 1; i < sorted.size(); i++) {
        T value = sorted.get(i);                         // element being inserted
        int j = i - 1;
        while (j >= 0 && order.compare(sorted.get(j), value) > 0) {
            sorted.set(j + 1, sorted.get(j));            // shift larger neighbour right
            j--;
        }
        sorted.set(j + 1, value);                        // drop value into the gap
    }
    return sorted;
}
```

**How it was implemented:**
1. **Copy first.** `new ArrayList<>(source)`, so the caller's list is never changed.
2. **Grow a sorted prefix.** The outer loop starts at index 1, because index 0 on its own is already sorted, and takes the element at `i` as `value`.
3. **Slide larger elements right.** The inner loop walks left from `i - 1`. While the neighbour should come after `value` (the caller's `Comparator` decides), it is copied one slot to the right.
4. **Drop the value into the gap.** When the loop stops, `value` is placed at `j + 1`. After the last pass the whole list is sorted.
5. **Where it is used.** Products A–Z (`sortProductsByName`), sales newest-first (`sortSalesByDate`), products by SKU before every binary search, and activities by time in `restoreActivities`. It is stable and fast on nearly sorted data.

**Selection sort** — repeatedly find the smallest remaining element and swap it into place:

```java
public static <T> List<T> selectionSort(List<T> source, Comparator<? super T> order) {
    ArrayList<T> sorted = new ArrayList<>(source);       // sort a copy
    for (int i = 0; i < sorted.size() - 1; i++) {
        int best = i;                                    // best candidate for slot i
        for (int j = i + 1; j < sorted.size(); j++) {
            if (order.compare(sorted.get(j), sorted.get(best)) < 0) best = j;
        }
        T temp = sorted.get(i);                          // swap slot i with the best element
        sorted.set(i, sorted.get(best));
        sorted.set(best, temp);
    }
    return sorted;
}
```

**How it was implemented:**
1. **Copy first.** Same as insertion sort: sort a copy.
2. **Fix one position per pass.** The outer loop visits each slot `i` from the left; slots before `i` are already final.
3. **Find the best remaining element.** The inner loop scans `i + 1` to the end and remembers the index of the element that comes first under the `Comparator`.
4. **Swap it into place.** A three-step swap (save slot `i`, copy the best element into it, put the old occupant where the best one was). That is at most one swap per position, n−1 in total, but always O(n²) comparisons.
5. **Where it is used.** Products by stock low to high (`sortProductsByQuantity`, comparing `qtyOnHand`) and sales by highest total (`sortSalesByTotal`).

| Algorithm | Method | Used for | Triggered from |
|---|---|---|---|
| **Insertion sort** | `insertionSort` (line 18) | Products by name A–Z; sales newest-first; products by SKU (before binary search); activities by time | Products ▸ "Name A–Z · insertion sort"; Sales ▸ "Newest first · insertion sort"; Reports ▸ "Best sellers · insertion sort" |
| **Selection sort** | `selectionSort` (line 36) | Products by stock low→high; sales by highest total | Products ▸ "Stock low to high · selection sort"; Sales ▸ "Highest total · selection sort"; Reports ▸ "Most profitable · selection sort" |

The sort choice is visible in the drop-down labels so the algorithm in use can be demonstrated live. The service methods that call them are `sortProductsByName`, `sortProductsByQuantity`, `sortSalesByDate`, `sortSalesByTotal` in [`PosService.java`](src/main/java/com/kofi/pos/service/PosService.java). The JavaFX tables have their built-in column sorting disabled (`setSortPolicy(ignored -> false)`) so only these algorithms control row order.

**How to use it in the app:** on **Products**, switch the sort drop-down between *Name A–Z · insertion sort* and *Stock low to high · selection sort*. On **Sales & Receipts**, switch between *Newest first · insertion sort* and *Highest total · selection sort*. The table re-orders using the named algorithm.

---

## Other implemented requirements

### Reset data to default
- **Button:** Settings ▸ "Reset data" card ▸ **Reset data to default** (asks for confirmation).
- **Flow:** [`SettingsView.resetPanel`](src/main/java/com/kofi/pos/ui/view/SettingsView.java) → `PosService.resetToDefaults()` → `PosRepository.resetToDefaults()` → `CsvStore.restoreDefaults()`.
- **The default CSV:** the six files in [`src/main/resources/seed/`](src/main/resources/seed/) are the default dataset. Reset overwrites the live files in `data/` with them and reloads memory (including the cart, activity stack and restock queue). Edit the seed files to change what "default" means.
- **Result:** the 20 Kofi menu items (placeholder prices, stock 50 each), no sales or movements, store settings back to "Kofi", and the `admin / admin123` login.

### Messages — success, error and confirmation notifications
The system always tells the user what happened. There are four kinds of message:

**1. Success (top-bar notice)** — [`PosApp.showNotice`](src/main/java/com/kofi/pos/app/PosApp.java) shows a green message in the top bar. Every screen receives it as a `Consumer<String> notice` callback and calls it after an action succeeds.

```java
private void showNotice(String message) {
    if (statusLabel != null) {
        statusLabel.setText(message);
        statusLabel.getStyleClass().remove("status-error");
        statusLabel.getStyleClass().add("status-success");   // green styling
    }
}

// a screen reporting success (StockView):
service.moveStock(...);
notice.accept("Stock movement saved");
```

Other success messages: "Store settings saved", "Data reset to default".

**2. Error (inline message on the form)** — when the service rejects an input it throws `IllegalArgumentException` (or saving throws `IOException`). The screen catches it and puts the message in an error label next to the form, so the user can fix the value without losing their place.

```java
try {
    service.updateSettings(new Settings(name.getText(), address.getText(), footer.getText()));
    notice.accept("Store settings saved");
    settingsSaved.run();
} catch (IllegalArgumentException | IOException e) { error.setText(e.getMessage()); }
```

Examples of messages the user sees: "Choose an active product.", "This product is out of stock.", "Only 5 in stock", "Add a product before checkout."

**3. Confirmation (pop-up dialog)** — before a destructive action the system asks first with a JavaFX `Alert` of type `CONFIRMATION`. Nothing happens unless the user presses OK. Used when deleting a product, resetting data to default, and exiting with an unfinished cart.

```java
Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
        "This permanently erases the current data and restores the default data. Continue?",
        ButtonType.CANCEL, ButtonType.OK);
confirm.initOwner(stage);
confirm.setTitle("Reset data");
confirm.setHeaderText("Reset all data to default?");
if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return; // user backed out
```

**4. Fatal error (pop-up dialog)** — `PosApp.showFatal` shows an `Alert` of type `ERROR` for an unrecoverable startup problem (for example the data files cannot be loaded), then closes the app.

**How it was implemented:**
1. **One shared success channel.** `PosApp` owns a status label in the top bar and exposes `showNotice(String)`. It passes `this::showNotice` into every screen as a `Consumer<String> notice`, so screens never touch the label themselves. A screen calls `notice.accept("...")` only after the service call succeeded, which is why success text always means the data was saved.
2. **Errors stay with the form.** `PosService` validates input and throws `IllegalArgumentException` with the exact sentence to show (or `IOException` if saving fails). The screen wraps the call in `try/catch` and puts `e.getMessage()` in the error label beside the form, so the service decides what is wrong and the screen only decides where to show it.
3. **Confirm before destroying.** Delete product, Reset data to default, Restore default stock and Exit with an unfinished cart each build an `Alert` of type `CONFIRMATION` with Cancel and OK. The action runs only when `showAndWait()` returns OK; any other answer returns early and nothing changes.
4. **Stop on fatal errors.** `PosApp.start` loads the CSV data inside a `try/catch`. If that throws `IOException`, `showFatal` shows an `ERROR` alert and closes the window, because the app cannot work without its data.
5. **Result.** Success is a non-blocking notice, errors appear where the user is working, confirmations block until the user decides, and fatal errors stop the app.

### Restore default stock
- **Button:** Stock ▸ "Default stock" card ▸ **Restore default stock** (asks for confirmation).
- **Flow:** [`StockView.resetPanel`](src/main/java/com/kofi/pos/ui/view/StockView.java) → `PosService.restoreDefaultStock()` → `PosRepository.defaultProducts()` → `CsvStore.readDefault()`.
- **What "default" means:** the `qty_on_hand` column of [`src/main/resources/seed/products.csv`](src/main/resources/seed/products.csv) (50 for each menu item). Change the seed file to change the default level.
- **Result:** if you have sold or adjusted stock (for example down to 10), pressing the button puts every product back to its default (50). Each change is logged as a movement: *Stock In* when stock goes up, *Adjust* when it goes down, reason "Default stock restored". Products, prices, sales and users are kept, and a "Default stock restored" entry is pushed on the activity stack. Products you created yourself have no default level and are left alone. The restock queue is refreshed, so restored products leave it.
- **Different from Reset data to default** on the Settings screen, which restores the whole sample data set and erases sales and history.

### Launcher
The app is still started through [`Launcher`](src/main/java/com/kofi/pos/Launcher.java): `pom.xml` sets it as the `javafx:run` main class, so `run.cmd`, `mvn javafx:run` and IDE runs all go through it.

## Code layout (where each concern lives)

```
com.kofi.pos
├── Launcher                     entry point (run this)
├── app/PosApp                   window, login, sidebar, navigation, wiring
├── ui/
│   ├── view/                    one class per screen + receipt dialog
│   └── common/                  shared UI helpers and the product table
├── service/PosService           business rules and the in-memory data structures
├── algorithm/                   hand-written sorting, searching, recursion
├── security/PasswordHasher      PBKDF2 password check
├── util/Money                   money rounding
├── data/                        PosRepository (interface), CsvPosRepository, StoreData; csv/ = CsvStore, CsvTable + one *Csv class per file
└── model/                       immutable records: Product, Sale, SaleLine, StockMovement, ...
```

See [docs/architecture.md](docs/architecture.md) for the dependency rules and [docs/code-walkthrough.md](docs/code-walkthrough.md) for the execution paths. Every Java file also carries a comment on each line explaining what it does.
