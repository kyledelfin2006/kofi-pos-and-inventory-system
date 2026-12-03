<div align="center">
  <img src="assets/Kofi_Logo_Text.png" alt="Kofi logo" width="360">
  <h1>Kofi POS &amp; Inventory</h1>
  
  <p><strong> An Offline Point-of-Sale and Inventory Management System for Local Cafe Owners in Kalibo. </strong></p>
  <p> Note: Kofi template — each coffee shop gets its own customized version.  </p>
</div>

## Take a look

![Kofi POS, products, and overview screens smoothly fading in order](assets/POS_Screenshots.gif)

## What is Kofi?

Kofi is a desktop point-of-sale and inventory app for a single local shop. Cashiers can build a cart, take cash, and create receipts; owners can manage the menu, track stock movements, and review sales from the same application.

Designed to be lightweight and affordable for local cafe owners.

At runtime, the app works without internet. It keeps live records in Java collections and saves them in a local SQLite database, so there is no database server or network service to set up.


## What you can do

- **Count the cash drawer:** Open a shift with its starting cash, then count it at closing to see whether it is short or over.
- **See what earns:** Rank best sellers and most profitable products, with gross profit for any date range.
- **Protect the shop's records:** Give cashiers their own accounts, and back up or restore the database from Settings.
- **Ring up a sale:** Find products by name or SKU, edit quantities, apply the Senior Citizen or PWD discount, enter cash tendered, and see the change due.
- **Manage the menu:** Add, edit, search, sort, deactivate, or remove products.
- **Track stock:** Record stock coming in, stock going out, and adjustments; review movement history and low-stock alerts.
- **Review transactions:** Search and sort sales, open receipt details, or void a sale with a reason and restore its stock.
- **Check the business:** See today's sales and recent activity on the dashboard, then view date-filtered sales and inventory cost reports.
- **Set up the shop:** Customize the store name, address, receipt footer, and sample data from Settings.

## Get started

### Requirements

- JDK 17 or newer
- Maven (or use `run.cmd` on Windows if Maven is available through PATH or the local Maven cache)

### Launch

On Windows, run:

```powershell
.\run.cmd
```

With Maven on your PATH, launch on any platform with:

```shell
mvn javafx:run
```

To open the project in an IDE, import it as a Maven project and run `com.kofi.pos.Launcher`.

### Demo sign-in

- **Username:** `admin`
- **Password:** `admin123`

A cashier account is also included: `cashier` / `cashier123`.

`admin` is the owner. Both passwords are public, so change them under **Settings → My password** (or **Accounts**) before real use; the sign-in screen stops showing each demo login once its password changes. Existing databases get the cashier account once, on upgrade, and you can remove it.

## Accounts and roles

| Can do | Owner | Cashier |
|---|---|---|
| Sell, use the cash drawer, change own password | Yes | Yes |
| View receipts and closed shifts | All | Own only |
| Overview, products, stock, voids | Yes | No |
| Reports, cost figures, store settings, accounts | Yes | No |
| Backup, restore, reset data | Yes | No |

The owner adds, removes and sets passwords for accounts in **Settings → Accounts**. Passwords need 6 to 128 characters. There is no recovery for a forgotten password if no other owner account exists, so keep a second owner account or note the password somewhere safe.

## Senior Citizen and PWD discount

1. On Point of Sale, set **Discount type** to Senior Citizen (20%) or PWD (20%).
2. Enter the cardholder name and ID number.
3. In **20% qty**, enter how many units of each item the cardholder personally consumes.

Only those units are discounted. One discount type and one cardholder apply per receipt. There is no custom peso discount.

| Shop setting | Calculation for a ₱112 item |
|---|---|
| Not VAT-registered (default) | 20% off the price: pay ₱89.60 |
| VAT-registered (**Settings**) | Remove 12% VAT (÷ 1.12), then 20% off: pay ₱80.00 |

Amounts are rounded to the centavo per line. Confirm these rules with your accountant before real use. Cardholder names and ID numbers are stored in the database and its backups, and appear on receipts that any signed-in user can open.

## Cash drawer

1. Open **Cash Drawer** and enter the opening cash.
2. Sell as usual.
3. At closing, count the drawer, enter the amount and choose **Close drawer**.

Cashiers count blind: while the shift is open they do not see cash sales, expected cash or the difference. The result appears once the shift is closed and can no longer be changed. The owner sees the figures at any time.

Expected cash is opening cash + completed sales during the shift − refunds. Voiding a sale from before the shift counts as a refund in the open shift; closed shifts never change. The app does not record other cash taken from or added to the drawer, and sales made while the drawer is closed belong to no shift.

## Profit report

**Reports → Product performance** ranks products by units sold or gross profit. Profit takes off each line's own discount and VAT exemption (older receipts share their discount across lines) and uses the cost price at the time of sale. Sales recorded before this feature have no stored cost and are shown as unknown rather than counted.

## Keyboard shortcuts

| Keys | Action |
|---|---|
| Ctrl+1 to Ctrl+8 | Switch between Overview, Point of Sale, Products, Stock, Sales & Receipts, Reports, Settings and Cash Drawer (cashiers have only Point of Sale, Sales & Receipts, Settings and Cash Drawer) |
| Ctrl+F or `/` | Move to the search box on the current screen |
| Ctrl+Enter | Complete the sale on Point of Sale (when the payment is valid) |
| Enter | Run the screen's main action, for example Complete sale from the cash field |
| Esc | Clear the search box or the current form; on Point of Sale, Esc pressed outside the search box clears the cart |

Shortcuts also appear in the sidebar and in button tooltips.

## Your local data

- On first launch, Kofi creates `data/kofi-pos.db` and loads its starter records from `src/main/resources/seed/seed.sql`.
- If legacy CSV records are present in `data/`, Kofi imports the records into their matching database tables in one transaction, then removes the migrated files.
- Changes are saved locally and remain after the app closes.
- Choose **Settings → Back up now** to save a copy of the records, and **Restore from backup** to load one. Restoring first saves the replaced data to `data/kofi-pos-before-restore.db`, then signs you out. Backups contain password hashes, so store them safely.
- Databases from earlier versions are upgraded automatically on first launch.
- Choose **Settings → Reset data to default** to restore the starter data.
- The sample menu includes 20 products: four coffee drinks in four sizes each, plus four food items. Starter prices, costs, and stock counts are placeholders; replace them with your shop's values.

## Tests

```shell
mvn test
```

The tests run against temporary databases and never touch `data/`.

## Built for CC 104

Required structures and algorithms support real app workflows:

- **Collections:** `ArrayList` for products and records, `LinkedList` for the editable POS cart, `Stack` for recent activity, and `Queue` for FIFO low-stock alerts.
- **Searching:** Linear search for product and receipt filters; binary search for exact SKU lookup in a sorted snapshot.
- **Sorting:** Handwritten insertion sort and selection sort for product, sale, and stock views.
- **Recursion:** Inventory valuation at cost.

## Under the hood

- **Platform:** JavaFX desktop app
- **Language:** Java 17
- **Build:** Maven
- **Persistence:** Local SQLite database; runtime records are held in Java collections
- **Package root:** `com.kofi.pos`

The app is organized into JavaFX views, store rules, domain models, and SQLite persistence. For the implementation details, see:

- [Architecture and design decisions](docs/architecture.md)
- [Code walkthrough](docs/code-walkthrough.md)
- [Requirements traceability](requirements.md)
