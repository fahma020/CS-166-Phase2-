// RecipeFinder.java
//Copied over given IMDB template first

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.sql.*;
import java.math.BigDecimal; // for grams in our data

public class RecipeFinder {
    // Change these settings to match your PostgreSQL database.
    private static final String URL = "jdbc:postgresql://localhost:5432/recipefinder?stringtype=unspecified";
    private static final String USER = "";
    private static final String PASSWORD = "";

    private Connection db;
    private JFrame frame;
    //sign in details
    private JComboBox<Choice> userBox;   
    private final java.util.List<Runnable> refreshOnUserChange = new java.util.ArrayList<>();

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new RecipeFinder().start());
    }

    private void start() {
        try {
            db = DriverManager.getConnection(URL, USER, PASSWORD);
            frame = new JFrame("RecipeFinder");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(1100, 650);
            frame.setLocationRelativeTo(null);
            frame.setLayout(new BorderLayout(8, 8));

            JLabel title = new JLabel("RecipeFinder");
            title.setFont(new Font("SansSerif", Font.BOLD, 24));
            title.setBorder(BorderFactory.createEmptyBorder(12, 14, 4, 14));
            userBox = choices("SELECT user_id, name FROM users ORDER BY user_id", false);
            JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT));
            header.add(title);
            header.add(new JLabel("Signed in as:"));
            header.add(userBox);
            frame.add(header, BorderLayout.NORTH);

            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Pantry", pantryTab());
            tabs.addTab("Recipes", recipesTab());
            tabs.addTab("Meal Plan & Shopping", mealPlanTab());
            tabs.addTab("Queries", queriesTab());
            tabs.addTab("Users", usersTab());
            frame.add(tabs, BorderLayout.CENTER);
            userBox.addActionListener(e -> { for (Runnable r : refreshOnUserChange) r.run(); });

            JLabel status = new JLabel("Connected to " + URL);
            status.setBorder(BorderFactory.createEmptyBorder(4, 14, 10, 14));
            frame.add(status, BorderLayout.SOUTH);

            frame.setVisible(true);
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(null,
                "Could not connect to PostgreSQL:\n" + e.getMessage()
                + "\n\nCheck the connection settings at the top of RecipeFinder.java.",
                "Connection error", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }

    // pantry tab
    private JPanel pantryTab() {
        JPanel p = basePanel();
        JTextField search = new JTextField();
        JButton find = new JButton("Search");
        JTable results = table();
        JButton add = new JButton("Add item");
        JButton edit = new JButton("Edit selected");
        JButton delete = new JButton("Delete selected");

        // query searching pantry iterms
        // use % for wildchard characters
        // https://stackoverflow.com/questions/54599696/what-does-the-symbol-do-at-the-end-of-a-string-in-sql
        Runnable runSearch = () -> query(results,
            "SELECT p.item_id, i.name, p.quantity, p.purchase_date, p.expiry_date, " +
            "p.expiry_date - CURRENT_DATE, p.price, s.name " +
            "FROM pantry p JOIN ingredient i ON i.ingredient_id = p.ingredient_id " +
            "LEFT JOIN store s ON s.store_id = p.store_id " +
            "WHERE p.user_id = ? AND LOWER(i.name) LIKE LOWER(?) ORDER BY p.expiry_date",
            new String[]{currentUser(), "%" + search.getText().trim() + "%"},
            "ID", "Ingredient", "Grams left", "Bought", "Expires", "Days left", "Price", "Store");

        // add values to pantry
        add.addActionListener(e -> {
            String[] v = form("Add pantry item",
                new String[]{"Ingredient (type any name)", "Grams", "Purchase date", "Expiry date", "Price ($)", "Store"},
                new Object[]{"", "", today(), "", "", choices("SELECT store_id, name || ' - ' || address FROM store ORDER BY name", true)}); // store dropdown
            if (v == null) return;
            if (v[0].isEmpty()) { message("Type an ingredient name."); return; }
            java.util.Map<String, String[]> newOnes = askNewIngredients(java.util.Arrays.asList(v[0]));
            if (newOnes == null) return;
            if (transaction(() -> {
                    exec("INSERT INTO pantry (item_id, ingredient_id, quantity, purchase_date, expiry_date, " + "price, store_id, user_id) " + "VALUES ((SELECT COALESCE(MAX(item_id), 0) + 1 FROM pantry), ?, ?, ?, ?, ?, ?, ?)", ingredientId(v[0], newOnes), v[1], v[2], v[3], v[4], v[5], currentUser());
                    return null;
                })) {
                message(newOnes.isEmpty() ? "Item added." : "Item added. New ingredient \"" + v[0] + "\" was created.");
                runSearch.run();
            }
        });

        // edit pantry values
        edit.addActionListener(e -> {
            String[] r = selectedRow(results);
            if (r == null) return;
            String[] v = form("Edit " + r[1], new String[]{"Grams left", "Expiry date", "Price ($)"}, new Object[]{r[2], r[4], r[6]});
            if (v != null && save("UPDATE pantry SET quantity = ?, expiry_date = ?, price = ? WHERE item_id = ?",v[0], v[1], v[2], r[0])) {
                message("Item updated.");
                runSearch.run();
            }
        });

        // delte pantry values
        delete.addActionListener(e -> {
            String[] r = selectedRow(results);
            if (r == null || !confirm("Delete " + r[1] + " (expires " + r[4] + ")?")) return;
            if (save("DELETE FROM pantry WHERE item_id = ?", r[0])) {
                message("Item deleted.");
                runSearch.run();
            }
        });

        find.addActionListener(e -> runSearch.run());
        search.addActionListener(e -> runSearch.run());
        refreshOnUserChange.add(runSearch);

        // panel
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(add);
        bottom.add(edit);
        bottom.add(delete);
        p.add(searchBar("Ingredient:", search, find), BorderLayout.NORTH);
        p.add(new JScrollPane(results), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        runSearch.run();
        return p;
    }

    // recipes tab
    private JPanel recipesTab() {
        JPanel p = basePanel();
        JTextField search = new JTextField();
        JButton find = new JButton("Search");
        JTextField maxMinutes = new JTextField(4);
        JCheckBox vegOnly = new JCheckBox("Vegetarian only");
        JTable results = table();
        JButton details = new JButton("Show recipe details");
        JButton addRecipe = new JButton("Add recipe");
        JButton addIngr = new JButton("Add ingredient");
        JButton cook = new JButton("Cook it / rate");
        JButton delete = new JButton("Delete");


        // searching for recipes
        Runnable runSearch = () -> query(results,
            "SELECT r.recipe_id, r.name, c.name, r.prep_minutes, r.servings, r.is_vegetarian, u.name " +
            "FROM recipe r JOIN cuisine c ON c.cuisine_id = r.cuisine_id " +
            "JOIN users u ON u.user_id = r.creator_id " +
            "WHERE LOWER(r.name || ' ' || c.name) LIKE LOWER(?) " +
            "AND COALESCE(r.prep_minutes, 0) <= COALESCE(?, 100000) " +
            "AND (r.is_vegetarian = TRUE OR ? = FALSE) " +
            "ORDER BY r.name LIMIT 200",
            new String[]{"%" + search.getText().trim() + "%", maxMinutes.getText().trim(),String.valueOf(vegOnly.isSelected())},
            "ID", "Recipe", "Cuisine", "Minutes", "Servings", "Vegetarian", "Created by");

        details.addActionListener(e -> {
            String[] r = selectedRow(results);
            if (r != null) recipeDetails(r[0]);
        });

        // add recipe
        addRecipe.addActionListener(e -> {
            String[] v = form("Add recipe (created by " + userBox.getSelectedItem() + ")",
                new String[]{"Name", "Instructions", "Prep minutes", "Servings", "Vegetarian", "Cuisine", "Number of ingredients"},
                new Object[]{"", "", "", "", new JCheckBox(), choices("SELECT cuisine_id, name FROM cuisine ORDER BY name", false), "1"}); // cuisine dropdown
            if (v == null) return;
            int count;
            try { count = Integer.parseInt(v[6]); } catch (NumberFormatException ex) { count = 0; }
            if (count < 1 || count > 20) { message("Number of ingredients must be a whole number between 1 & 20"); return; }

            String[] labels = new String[count * 2];
            Object[] fields = new Object[count * 2];
            for (int i = 0; i < count; i++) {
                labels[2 * i] = "Ingredient " + (i + 1);
                labels[2 * i + 1] = "Grams of ingredient " + (i + 1);
                fields[2 * i] = "";
                fields[2 * i + 1] = "";
            }
            String[] ing = form("Ingredients for " + v[0], labels, fields);
            if (ing == null) return;
            java.util.List<String> names = new java.util.ArrayList<>();
            for (int i = 0; i < count; i++) {
                String n = ing[2 * i];
                if (n.isEmpty()) { message("Ingredient " + (i + 1) + " has no name."); return; }
                for (String earlier : names)
                    if (earlier.equalsIgnoreCase(n)) { message(n + " is listed twice."); return; }
                names.add(n);
            }
            java.util.Map<String, String[]> newOnes = askNewIngredients(names);
            if (newOnes == null) return;
            if (transaction(() -> {
                    String id = rows("SELECT COALESCE(MAX(recipe_id), 0) + 1 FROM recipe").get(0)[0].toString();
                    exec("INSERT INTO recipe (recipe_id, name, instructions, prep_minutes, servings, " + "is_vegetarian, cuisine_id, creator_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, v[0], v[1], v[2], v[3], v[4], v[5], currentUser());
                    for (int i = 0; i < names.size(); i++) {
                        String problem = addIngredient(id, ingredientId(names.get(i), newOnes), ing[2 * i + 1]);
                        if (problem != null) return problem;
                    }
                    return null;
                })) {
                message("Recipe added with " + names.size() + " ingredient(s).");
                runSearch.run();
            }
        });

        // adding ingredients
        addIngr.addActionListener(e -> {
            String[] r = selectedRow(results);
            if (r == null) return;
            String[] v = form("Add ingredient to " + r[1], new String[]{"Ingredient (type any name)", "Grams needed"}, new Object[]{"", ""});
            if (v == null) return;
            if (v[0].isEmpty()) { message("Type an ingredient name."); return; }
            java.util.Map<String, String[]> newOnes = askNewIngredients(java.util.Arrays.asList(v[0]));
            if (newOnes != null && transaction(() -> addIngredient(r[0], ingredientId(v[0], newOnes), v[1])))
                message("Ingredient added.");
        });

        cook.addActionListener(e -> {
            String[] r = selectedRow(results);
            if (r == null) return;
            String[] v = form("Cook / rate " + r[1],
                new String[]{"Rating", "Date cooked", "Use up my pantry ingredients"},
                new Object[]{fixed(true, "1", "2", "3", "4", "5"), today(), new JCheckBox("", true)});
            if (v != null && transaction(() -> cookRecipe(r[0], v[0], v[1], v[2].equals("true"))))
                message(v[2].equals("true") ? "Cooked! Your pantry amounts were reduced." : "Saved.");
        });

        delete.addActionListener(e -> {
            String[] r = selectedRow(results);
            if (r == null || !confirm("Delete recipe " + r[1] + "?\n"
                    + "Its ingredient list, ratings and meal plans will be deleted too.")) return;
            if (save("DELETE FROM recipe WHERE recipe_id = ?", r[0])) {
                message("Recipe deleted.");
                runSearch.run();
            }
        });

        find.addActionListener(e -> runSearch.run());
        search.addActionListener(e -> runSearch.run());
        maxMinutes.addActionListener(e -> runSearch.run());
        vegOnly.addActionListener(e -> runSearch.run());

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT));
        filters.add(new JLabel("Max minutes:"));
        filters.add(maxMinutes);
        filters.add(vegOnly);
        JPanel top = new JPanel(new BorderLayout());
        top.add(searchBar("Recipe or cuisine:", search, find), BorderLayout.NORTH);
        top.add(filters, BorderLayout.SOUTH);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(details);
        bottom.add(addRecipe);
        bottom.add(addIngr);
        bottom.add(cook);
        bottom.add(delete);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(results), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        runSearch.run();
        return p;
    }

    // Adds one ingredient to a recipe, then checks Phase 1 business rule 1 - sends error message or null if no error 
    private String addIngredient(String recipeId, String ingredientId, String grams) throws SQLException {
        exec("INSERT INTO recipe_ingredient (recipe_id, ingredient_id, required_amount_g) VALUES (?, ?, ?)", recipeId, ingredientId, grams); // used in - recipes and ingredeints
        if (!rows("SELECT * FROM veg_rule_violations WHERE recipe_id = ?", recipeId).isEmpty()) return "A vegetarian recipe cannot contain meat or seafood.\nNothing was saved."; // check veg or not
        return null;
    }

    // Allowed values of ingredient.category (the CHECK constraint in project_schema.sql)
    private static final String[] CATEGORIES = {"produce", "dairy", "meat", "seafood", "grain", "canned", "spice", "condiment", "baking", "other"};

    // Looks up an ingredient by name, ignoring upper/lower case. Returns its id, or null if it is new.
    private String findIngredient(String name) throws SQLException {
        java.util.List<Object[]> r = rows("SELECT ingredient_id FROM ingredient WHERE LOWER(name) = LOWER(?)", name);
        return r.isEmpty() ? null : r.get(0)[0].toString();
    }

    // For each typed name that is not in the ingredient table yet check category, commin and other features before adding 
    private java.util.Map<String, String[]> askNewIngredients(java.util.List<String> names) {
        java.util.List<String> fresh = new java.util.ArrayList<>();
        try {
            for (String n : names)
                if (findIngredient(n) == null) fresh.add(n);
        } catch (SQLException e) { sqlError(e); return null; }
        java.util.Map<String, String[]> out = new java.util.HashMap<>();
        if (fresh.isEmpty()) return out;
        String[] labels = new String[fresh.size() * 2];
        Object[] fields = new Object[fresh.size() * 2];
        for (int i = 0; i < fresh.size(); i++) {
            labels[2 * i] = fresh.get(i) + ": category";
            labels[2 * i + 1] = fresh.get(i) + ": common item (salt, oil...)";
            fields[2 * i] = fixed(false, CATEGORIES);
            fields[2 * i + 1] = new JCheckBox();
        }
        String[] v = form("New ingredient(s) - check the spelling, then describe them", labels, fields);
        if (v == null) return null;
        for (int i = 0; i < fresh.size(); i++)
            out.put(fresh.get(i).toLowerCase(), new String[]{v[2 * i], v[2 * i + 1]});
        return out;
    }

    // returns the ingredient's id, inserting the ingredient first if it is new.
    private String ingredientId(String name, java.util.Map<String, String[]> newOnes) throws SQLException {
        String id = findIngredient(name);
        if (id != null) return id;
        String[] info = newOnes.get(name.toLowerCase());
        if (info == null) throw new SQLException("Ingredient " + name + " was not found.");
        id = rows("SELECT COALESCE(MAX(ingredient_id), 0) + 1 FROM ingredient").get(0)[0].toString();
        exec("INSERT INTO ingredient (ingredient_id, name, category, is_common) VALUES (?, ?, ?, ?)", id, name, info[0], info[1]); // new ingredient
        return id;
    }

    // Cook it -  take each ingredient from the pantry then save the rating. choose based on expiry date
    private String cookRecipe(String recipeId, String rating, String date, boolean useUp) throws SQLException {
        String user = currentUser();
        if (useUp) {
            // what recipe requires 
            for (Object[] need : rows(
                    "SELECT ri.ingredient_id, i.name, ri.required_amount_g " +
                    "FROM recipe_ingredient ri JOIN ingredient i ON i.ingredient_id = ri.ingredient_id " +
                    "WHERE ri.recipe_id = ? AND i.is_common = FALSE", recipeId)) {
                BigDecimal left = (BigDecimal) need[2];
                // batch use
                for (Object[] batch : rows(
                        "SELECT item_id, quantity FROM pantry WHERE user_id = ? AND ingredient_id = ? " +
                        "AND quantity > 0 AND expiry_date >= CURRENT_DATE ORDER BY expiry_date",
                        user, need[0].toString())) {
                    if (left.signum() == 0) break;
                    BigDecimal take = left.min((BigDecimal) batch[1]);
                    //remove grams
                    exec("UPDATE pantry SET quantity = quantity - ? WHERE item_id = ?", take.toString(), batch[0].toString());
                    left = left.subtract(take);
                }
                if (left.signum() > 0)
                    return "Not enough " + need[1] + " (short by " + left + " g).\nNothing was changed.";
            }
        }
        //save ratings
        if (exec("UPDATE cooks_rates SET rating = ?, cooked_date = ? WHERE user_id = ? AND recipe_id = ?", rating, date, user, recipeId) == 0)
            exec("INSERT INTO cooks_rates (user_id, recipe_id, rating, cooked_date) VALUES (?, ?, ?, ?)", user, recipeId, rating, date);
        return null;
    }

    // meal plan tab + shopping tab
    private JPanel mealPlanTab() {
        JPanel p = basePanel();
        JTable plan = table();
        JTable shopping = table();
        JButton add = new JButton("Plan a meal");
        JButton delete = new JButton("Remove selected meal");

        // shopping lists
        Runnable refresh = () -> {
            String u = currentUser();
            //planned meal 
            query(plan,
                "SELECT pm.planned_date, pm.meal_type, r.name, r.recipe_id " +
                "FROM plans_meals pm JOIN recipe r ON r.recipe_id = pm.recipe_id " +
                "WHERE pm.user_id = ? AND pm.planned_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 7 " +
                "ORDER BY pm.planned_date, pm.meal_type",
                new String[]{u}, "Date", "Meal", "Recipe", "Recipe ID");
            // shopping list - group by ingredients and sum and validate with cheap store as well as current amount of grams 
            query(shopping,
                "SELECT i.name, SUM(ri.required_amount_g), " +
                "  (SELECT COALESCE(SUM(p.quantity), 0) FROM pantry p " +
                "   WHERE p.user_id = ? AND p.ingredient_id = i.ingredient_id AND p.expiry_date >= CURRENT_DATE), " +
                "  (SELECT s.name || ' ($' || si.typical_price || ')' " +
                "   FROM store_ingredient si JOIN store s ON s.store_id = si.store_id " +
                "   WHERE si.ingredient_id = i.ingredient_id ORDER BY si.typical_price LIMIT 1) " +
                "FROM plans_meals pm JOIN recipe_ingredient ri ON ri.recipe_id = pm.recipe_id " +
                "JOIN ingredient i ON i.ingredient_id = ri.ingredient_id " +
                "WHERE pm.user_id = ? AND pm.planned_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 7 " +
                "AND i.is_common = FALSE " +
                "GROUP BY i.ingredient_id, i.name " +
                "HAVING SUM(ri.required_amount_g) > " +
                "  (SELECT COALESCE(SUM(p.quantity), 0) FROM pantry p " +
                "   WHERE p.user_id = ? AND p.ingredient_id = i.ingredient_id AND p.expiry_date >= CURRENT_DATE) " +
                "ORDER BY i.name",
                new String[]{u, u, u}, "Ingredient", "Grams needed", "Grams on hand", "Cheapest store");
        };

        // contains planning and removing meals 
        add.addActionListener(e -> {
            String[] v = form("Plan a meal", new String[]{"Recipe", "Date", "Meal"},
                new Object[]{choices("SELECT recipe_id, name FROM recipe ORDER BY name", false), today(), fixed(false, "breakfast", "lunch", "dinner", "snack")}); // recipe dropdown
            if (v != null && save("INSERT INTO plans_meals (user_id, recipe_id, planned_date, meal_type) " + "VALUES (?, ?, ?, ?)", currentUser(), v[0], v[1], v[2])) {
                message("Meal planned.");
                refresh.run();
            }
        });

        delete.addActionListener(e -> {
            String[] r = selectedRow(plan);
            if (r == null || !confirm("Remove " + r[2] + " (" + r[1] + " on " + r[0] + ")?")) return;
            if (save("DELETE FROM plans_meals WHERE user_id = ? AND recipe_id = ? " + "AND planned_date = ? AND meal_type = ?", currentUser(), r[3], r[0], r[1])) {
                message("Meal removed.");
                refresh.run();
            }
        });
        refreshOnUserChange.add(refresh);

        JPanel planBox = new JPanel(new BorderLayout(4, 4));
        planBox.setBorder(BorderFactory.createTitledBorder("Planned meals (next week)"));
        planBox.add(new JScrollPane(plan), BorderLayout.CENTER);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(add);
        bottom.add(delete);
        planBox.add(bottom, BorderLayout.SOUTH);
        JPanel shopBox = new JPanel(new BorderLayout(4, 4));
        shopBox.setBorder(BorderFactory.createTitledBorder("Shopping list (what the plan is missing)"));
        shopBox.add(new JScrollPane(shopping), BorderLayout.CENTER);

        JPanel middle = new JPanel(new GridLayout(1, 2, 10, 0));
        middle.add(planBox);
        middle.add(shopBox);
        p.add(middle, BorderLayout.CENTER);
        refresh.run();
        return p;
    }

    // queries tab
    // makes use of CASE and COALESCE, EXTRACT, postgreSQL admin functions
    // https://www.postgresql.org/docs/current/functions-admin.html

    private static final String[][] QUERIES = {
        {"1. Cook Now: recipes I can make right now",
         "Every non-common ingredient is covered by my unexpired pantry. [NOT EXISTS + correlated subquery]",
         "ID, Recipe, Minutes",
         "SELECT r.recipe_id, r.name, r.prep_minutes FROM recipe r " +
         "WHERE NOT EXISTS (" +
         "  SELECT * FROM recipe_ingredient ri JOIN ingredient i ON i.ingredient_id = ri.ingredient_id " +
         "  WHERE ri.recipe_id = r.recipe_id AND i.is_common = FALSE " +
         "  AND ri.required_amount_g > (SELECT COALESCE(SUM(p.quantity), 0) FROM pantry p " +
         "      WHERE p.user_id = ? AND p.ingredient_id = ri.ingredient_id AND p.expiry_date >= CURRENT_DATE)) " +
         "ORDER BY r.name"},

        {"2. Use It Up: makeable recipes that use food expiring soonest",
         "Cook Now recipes ranked by how many of their ingredients expire in 3 days. [COUNT + ORDER BY DESC]",
         "ID, Recipe, Ingredients expiring in 3 days",
         "SELECT r.recipe_id, r.name, COUNT(DISTINCT p.ingredient_id) " +
         "FROM recipe r JOIN recipe_ingredient ri ON ri.recipe_id = r.recipe_id " +
         "LEFT JOIN pantry p ON p.ingredient_id = ri.ingredient_id AND p.user_id = ? " +
         "  AND p.quantity > 0 AND p.expiry_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 3 " +
         "WHERE NOT EXISTS (" +
         "  SELECT * FROM recipe_ingredient ri2 JOIN ingredient i ON i.ingredient_id = ri2.ingredient_id " +
         "  WHERE ri2.recipe_id = r.recipe_id AND i.is_common = FALSE " +
         "  AND ri2.required_amount_g > (SELECT COALESCE(SUM(p2.quantity), 0) FROM pantry p2 " +
         "      WHERE p2.user_id = ? AND p2.ingredient_id = ri2.ingredient_id AND p2.expiry_date >= CURRENT_DATE)) " +
         "GROUP BY r.recipe_id, r.name " +
         "ORDER BY COUNT(DISTINCT p.ingredient_id) DESC, r.name"},

        {"3. Expiring Soon: my household's items expiring in 3 days",
         "Each item with who bought it and where. [Multi-table join: pantry, users, ingredient, store]",
         "Owner, Ingredient, Grams left, Expires, Bought at",
         "SELECT u.name, i.name, p.quantity, p.expiry_date, s.name " +
         "FROM pantry p JOIN users u ON u.user_id = p.user_id " +
         "JOIN ingredient i ON i.ingredient_id = p.ingredient_id " +
         "LEFT JOIN store s ON s.store_id = p.store_id " +
         "WHERE p.user_id IN (SELECT m.user_id FROM users m WHERE m.user_id = ? OR m.household_name = (SELECT household_name FROM users WHERE user_id = ?)) "  +
         "AND p.quantity > 0 AND p.expiry_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 3 " +
         "ORDER BY p.expiry_date, u.name"},

        // using extract function - sql
        {"4. Spending by Store: what I spent at each store per month",
         "Number of items and total price per store per month. [COUNT, SUM, GROUP BY]",
         "Year, Month, Store, Address, Items, Total spent",
         "SELECT EXTRACT(YEAR FROM p.purchase_date), EXTRACT(MONTH FROM p.purchase_date), " +
         "s.name, s.address, COUNT(*), SUM(p.price) " +
         "FROM pantry p JOIN store s ON s.store_id = p.store_id WHERE p.user_id = ? " +
         "GROUP BY EXTRACT(YEAR FROM p.purchase_date), EXTRACT(MONTH FROM p.purchase_date), " +
         "s.store_id, s.name, s.address " +
         "ORDER BY 1, 2, 6 DESC"},

        {"5. Spending by Category: what I spent per ingredient category per month",
         "Total price per category (produce, dairy, meat, ...) per month. [SUM, GROUP BY]",
         "Year, Month, Category, Total spent",
         "SELECT EXTRACT(YEAR FROM p.purchase_date), EXTRACT(MONTH FROM p.purchase_date), " +
         "i.category, SUM(p.price) " +
         "FROM pantry p JOIN ingredient i ON i.ingredient_id = p.ingredient_id " +
         "WHERE p.user_id = ? AND p.price IS NOT NULL " +
         "GROUP BY EXTRACT(YEAR FROM p.purchase_date), EXTRACT(MONTH FROM p.purchase_date), i.category " +
         "ORDER BY 1, 2, 4 DESC"},

        // use ROUND
        {"6. Top-Rated: best recipes per cuisine (all users, at least 2 ratings)",
         "Average rating per recipe, grouped by cuisine, best first. [AVG, HAVING, ORDER BY DESC]",
         "Cuisine, Recipe, Average rating, Ratings",
         "SELECT c.name, r.name, ROUND(AVG(cr.rating), 2), COUNT(cr.rating) " +
         "FROM cooks_rates cr JOIN recipe r ON r.recipe_id = cr.recipe_id " +
         "JOIN cuisine c ON c.cuisine_id = r.cuisine_id WHERE cr.rating IS NOT NULL " +
         "GROUP BY c.name, r.recipe_id, r.name HAVING COUNT(cr.rating) >= 2 " +
         "ORDER BY c.name, AVG(cr.rating) DESC"},

        {"7. Waste Report: my household's items that expired before being used",
         "Expired items that still had food left, most expensive first. [Team's choice: join + date filter]",
         "Owner, Ingredient, Grams wasted, Expired on, Price paid",
         "SELECT u.name, i.name, p.quantity, p.expiry_date, p.price " +
         "FROM pantry p JOIN users u ON u.user_id = p.user_id " +
         "JOIN ingredient i ON i.ingredient_id = p.ingredient_id " +
         "WHERE (p.user_id = ? OR u.household_name = (SELECT household_name FROM users WHERE user_id = ?)) " +
         "AND p.expiry_date < CURRENT_DATE AND p.quantity > 0 " +
         "ORDER BY p.price DESC"},

        {"8. Never Tried: recipes nobody in my household has cooked",
         "Recipes with no cooks_rates row from me or my household. [Anti-join with NOT EXISTS]",
         "ID, Recipe, Cuisine",
         "SELECT r.recipe_id, r.name, c.name FROM recipe r JOIN cuisine c ON c.cuisine_id = r.cuisine_id " +
         "WHERE NOT EXISTS (" +
         "  SELECT * FROM cooks_rates cr JOIN users u ON u.user_id = cr.user_id " +
         "  WHERE cr.recipe_id = r.recipe_id " +
         "  AND (u.user_id = ? OR u.household_name = (SELECT household_name FROM users WHERE user_id = ?))) " +
         "ORDER BY r.name LIMIT 200"},

        {"9. Almost There: recipes I am only 1-2 ingredients short of",
         "Nearly makeable recipes and exactly which ingredients are missing. [Subquery + IN + GROUP BY/HAVING]",
         "Recipe, Missing ingredient, Grams needed",
         "SELECT r.name, i.name, ri.required_amount_g " +
         "FROM recipe r JOIN recipe_ingredient ri ON ri.recipe_id = r.recipe_id " +
         "JOIN ingredient i ON i.ingredient_id = ri.ingredient_id " +
         "WHERE i.is_common = FALSE " +
         "AND ri.required_amount_g > (SELECT COALESCE(SUM(p.quantity), 0) FROM pantry p " +
         "    WHERE p.user_id = ? AND p.ingredient_id = ri.ingredient_id AND p.expiry_date >= CURRENT_DATE) " +
         "AND r.recipe_id IN (" +
         "  SELECT ri2.recipe_id FROM recipe_ingredient ri2 " +
         "  JOIN ingredient i2 ON i2.ingredient_id = ri2.ingredient_id " +
         "  WHERE i2.is_common = FALSE " +
         "  AND ri2.required_amount_g > (SELECT COALESCE(SUM(p2.quantity), 0) FROM pantry p2 " +
         "      WHERE p2.user_id = ? AND p2.ingredient_id = ri2.ingredient_id AND p2.expiry_date >= CURRENT_DATE) " +
         "  GROUP BY ri2.recipe_id HAVING COUNT(*) BETWEEN 1 AND 2) " +
         "ORDER BY r.name, i.name"}
    };

    private JPanel queriesTab() {
        JPanel p = basePanel();
        JComboBox<String> which = new JComboBox<>();
        for (String[] r : QUERIES) which.addItem(r[0]);
        JButton run = new JButton("Run query");
        JLabel about = new JLabel(" ");
        JLabel count = new JLabel(" ");
        JTable results = table();

        Runnable runReport = () -> {
            String[] r = QUERIES[which.getSelectedIndex()];
            about.setText(r[1]);
            String[] params = new String[r[3].length() - r[3].replace("?", "").length()];
            java.util.Arrays.fill(params, currentUser());
            int n = query(results, r[3], params, r[2].split(", "));
            count.setText(n < 0 ? " " : n + " row(s)" + (n == 0 ? ": no matching records." : ""));
        };
        which.addActionListener(e -> runReport.run());
        run.addActionListener(e -> runReport.run());
        refreshOnUserChange.add(runReport);

        JPanel bar = new JPanel(new BorderLayout(8, 0));
        bar.add(new JLabel("Query:"), BorderLayout.WEST);
        bar.add(which, BorderLayout.CENTER);
        bar.add(run, BorderLayout.EAST);
        JPanel top = new JPanel(new BorderLayout(4, 4));
        top.add(bar, BorderLayout.NORTH);
        top.add(about, BorderLayout.SOUTH);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(results), BorderLayout.CENTER);
        p.add(count, BorderLayout.SOUTH);
        runReport.run();
        return p;
    }

    // user tab
    private JPanel usersTab() {
        JPanel p = basePanel();
        JTextField search = new JTextField();
        JButton find = new JButton("Search");
        JTable results = table();
        JButton add = new JButton("Add user");
        JButton edit = new JButton("Edit selected");
        JButton delete = new JButton("Delete selected");
        String[] labels = {"Name", "Email", "Vegetarian", "Household"};

        Runnable runSearch = () -> query(results,
            "SELECT user_id, name, email, is_vegetarian, household_name FROM users " +
            "WHERE LOWER(name || ' ' || COALESCE(household_name, '')) LIKE LOWER(?) ORDER BY user_id LIMIT 200",
            new String[]{"%" + search.getText().trim() + "%"},
            "ID", "Name", "Email", "Vegetarian", "Household");

        add.addActionListener(e -> {
            String[] v = form("Add user", labels, new Object[]{"", "", new JCheckBox(), ""});
            if (v != null && save("INSERT INTO users (user_id, name, email, is_vegetarian, household_name) " + "VALUES ((SELECT COALESCE(MAX(user_id), 0) + 1 FROM users), ?, ?, ?, ?)", v[0], v[1], v[2], v[3])) {
                message("User added.");
                runSearch.run();
                reloadUsers();
            }
        });

        edit.addActionListener(e -> {
            String[] r = selectedRow(results);
            if (r == null) return;
            String[] v = form("Edit " + r[1], labels,
                new Object[]{r[1], r[2], new JCheckBox("", r[3].equals("true")), r[4]});
            if (v != null && save("UPDATE users SET name = ?, email = ?, is_vegetarian = ?, household_name = ? " + "WHERE user_id = ?", v[0], v[1], v[2], v[3], r[0])) {
                message("User updated.");
                runSearch.run();
                reloadUsers();
            }
        });

        delete.addActionListener(e -> {
            String[] r = selectedRow(results);
            if (r == null || !confirm("Delete user " + r[1] + "?\n" + "Their pantry, ratings and meal plans will be deleted too.")) return;
            if (save("DELETE FROM users WHERE user_id = ?", r[0])) {
                message("User deleted.");
                runSearch.run();
                reloadUsers();
            }
        });

        find.addActionListener(e -> runSearch.run());
        search.addActionListener(e -> runSearch.run());

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(add);
        bottom.add(edit);
        bottom.add(delete);
        p.add(searchBar("Name or household:", search, find), BorderLayout.NORTH);
        p.add(new JScrollPane(results), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        runSearch.run();
        return p;
    }


    private JPanel basePanel() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        return p;
    }

    private JPanel searchBar(String label, JTextField field, JButton button) {
        JPanel p = new JPanel(new BorderLayout(8, 0));
        p.add(new JLabel(label), BorderLayout.WEST);
        p.add(field, BorderLayout.CENTER);
        p.add(button, BorderLayout.EAST);
        return p;
    }

    private JTable table() {
        JTable t = new JTable();
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setAutoCreateRowSorter(true);
        return t;
    }

    private void setRows(JTable table, String[] columns, java.util.List<Object[]> rows) {
        table.setModel(new DefaultTableModel(rows.toArray(new Object[0][]), columns) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        });
        table.setFillsViewportHeight(true);
    }

    // Runs a SELECT and shows it in the table. Returns the row count, or -1 
    private int query(JTable table, String sql, String[] params, String... columns) {
        try {
            java.util.List<Object[]> rows = rows(sql, params);
            setRows(table, columns, rows);
            return rows.size();
        } catch (SQLException e) { sqlError(e); return -1; }
    }

    // Runs a SELECT and returns its rows 
    private java.util.List<Object[]> rows(String sql, String... params) throws SQLException {
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                int n = rs.getMetaData().getColumnCount();
                java.util.List<Object[]> rows = new java.util.ArrayList<>();
                while (rs.next()) {
                    Object[] row = new Object[n];
                    for (int i = 0; i < n; i++) row[i] = rs.getObject(i + 1);
                    rows.add(row);
                }
                return rows;
            }
        }
    }

    // Fills the ? placeholders with setString, empty = NULL
    private void bind(PreparedStatement ps, String... params) throws SQLException {
        for (int i = 0; i < params.length; i++)
            ps.setString(i + 1, params[i] == null || params[i].isEmpty() ? null : params[i]);
    }

    private void recipeDetails(String recipeId) {
        String sql = "SELECT r.name, c.name, r.instructions FROM recipe r " + "JOIN cuisine c ON c.cuisine_id = r.cuisine_id WHERE r.recipe_id = ?";
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setString(1, recipeId);
            // ingredient lines 
            // use CASE
            try (ResultSet rs = ps.executeQuery()) {
                // also check cooked by 
                if (!rs.next()) { message("Recipe not found."); return; }
                StringBuilder s = new StringBuilder(rs.getString(1) + " (" + rs.getString(2) + ")\n\n");
                s.append("INGREDIENTS\n").append(listForRecipe(
                    "SELECT i.name || ': ' || ri.required_amount_g || ' g' || " +
                    "CASE WHEN i.is_common THEN ' (common item)' ELSE '' END " +
                    "FROM recipe_ingredient ri JOIN ingredient i ON i.ingredient_id = ri.ingredient_id " +
                    "WHERE ri.recipe_id = ? ORDER BY i.name", recipeId));
                s.append("\nINSTRUCTIONS\n  ").append(rs.getString(3)).append("\n");
                s.append("\nCOOKED BY\n").append(listForRecipe(
                    "SELECT u.name || ' on ' || cr.cooked_date || COALESCE(', rated ' || cr.rating || '/5', ', not rated') " +
                    "FROM cooks_rates cr JOIN users u ON u.user_id = cr.user_id " +
                    "WHERE cr.recipe_id = ? ORDER BY cr.cooked_date DESC", recipeId));
                JTextArea area = new JTextArea(s.toString(), 22, 60);
                area.setEditable(false);
                area.setLineWrap(true);
                area.setWrapStyleWord(true);
                area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
                JOptionPane.showMessageDialog(frame, new JScrollPane(area), "Recipe details", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (SQLException e) { sqlError(e); }
    }

    private String listForRecipe(String sql, String recipeId) throws SQLException {
        StringBuilder result = new StringBuilder();
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setString(1, recipeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.append("  • ").append(rs.getString(1)).append("\n");
            }
        }
        return result.length() == 0 ? "  (No records found)\n" : result.toString();
    }

    private void message(String text) {
        JOptionPane.showMessageDialog(frame, text);
    }

    // error messages user friendly 
    private void sqlError(SQLException e) {
        String code = e.getSQLState() == null ? "" : e.getSQLState();
        String why;
        if (code.equals("23505")) why = "That record already exists";
        else if (code.equals("23503")) why = e.getMessage().contains("still referenced")
                ? "This record cannot be deleted because other records still use it\n"
                : "That choice no longer exists. Refresh and try again.";
        else if (code.equals("23514")) why = "A value breaks a rule: amounts and prices cannot be negative,\n"  + "and the expiry date cannot be before the purchase date.";
        else if (code.equals("23502")) why = "A required box is empty.";
        else if (code.startsWith("22")) why = "A value has the wrong format.\n" + "Numbers look like 250 or 3.99, dates like 2026-12-01.";
        else if (code.startsWith("08")) why = "The connection to the database was lost.";
        else why = "Query failed.";
        JOptionPane.showMessageDialog(frame, why + "\n\nDetails: " + e.getMessage(), "Database error", JOptionPane.ERROR_MESSAGE);
    }

    // shows the name, remeber id for dropdown
    private static class Choice {
        final String id, name;
        Choice(String id, String name) { this.id = id; this.name = name; }
        @Override public String toString() { return name; }
    }

    // Drop-down user picks name 
    private JComboBox<Choice> choices(String sql, boolean allowNone) {
        JComboBox<Choice> box = new JComboBox<>();
        if (allowNone) box.addItem(new Choice(null, "(none)"));
        try {
            for (Object[] r : rows(sql)) box.addItem(new Choice(r[0].toString(), r[1].toString()));
        } catch (SQLException e) { sqlError(e); }
        return box;
    }

    // Drop-down with a fixed list of vals
    private JComboBox<Choice> fixed(boolean allowNone, String... values) {
        JComboBox<Choice> box = new JComboBox<>();
        if (allowNone) box.addItem(new Choice(null, "(none)"));
        for (String v : values) box.addItem(new Choice(v, v));
        return box;
    }

    private String currentUser() {
        Choice c = (Choice) userBox.getSelectedItem();
        return c == null ? null : c.id;
    }

    // Re-read which user signed in after inserts, updates, deletes -  reload page and see updated 
    private void reloadUsers() {
        String keep = currentUser();
        userBox.setModel(choices("SELECT user_id, name FROM users ORDER BY user_id", false).getModel());
        for (int i = 0; i < userBox.getItemCount(); i++)
            if (userBox.getItemAt(i).id.equals(keep)) userBox.setSelectedIndex(i);
    }

    private String today() {
        return java.time.LocalDate.now().toString();
    }

    // Values of the selected row as text, or null f no row is selected.
    private String[] selectedRow(JTable t) {
        int row = t.getSelectedRow();
        if (row < 0) { message("Select a row first."); return null; }
        row = t.convertRowIndexToModel(row);
        String[] values = new String[t.getModel().getColumnCount()];
        for (int c = 0; c < values.length; c++) {
            Object v = t.getModel().getValueAt(row, c);
            values[c] = v == null ? "" : v.toString();
        }
        return values;
    }

    // Pop-up form. 
    private String[] form(String title, String[] labels, Object[] fields) {
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        JComponent[] inputs = new JComponent[fields.length];
        for (int i = 0; i < fields.length; i++) {
            inputs[i] = fields[i] instanceof JComponent ? (JComponent) fields[i] : new JTextField((String) fields[i], 22);
            p.add(new JLabel(labels[i]));
            p.add(inputs[i]);
        }
        if (JOptionPane.showConfirmDialog(frame, p, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
        String[] out = new String[fields.length];
        for (int i = 0; i < fields.length; i++) {
            if (inputs[i] instanceof JTextField) out[i] = ((JTextField) inputs[i]).getText().trim();
            else if (inputs[i] instanceof JCheckBox) out[i] = String.valueOf(((JCheckBox) inputs[i]).isSelected());
            else {
                Choice c = (Choice) ((JComboBox<?>) inputs[i]).getSelectedItem();
                out[i] = c == null ? null : c.id;
            }
        }
        return out;
    }

    private boolean confirm(String text) {
        return JOptionPane.showConfirmDialog(frame, text, "Please confirm",
            JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    // Runs INSERT / UPDATE / DELETE - how many rows changed
    private int exec(String sql, String... params) throws SQLException {
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        }
    }

    // The steps of one transaction. Returns a problem message to cancel everything, or null.
    private interface Steps { String run() throws SQLException; }

    // All-or-nothing concept -  commit if every step worked, otherwise roll back.
    private boolean transaction(Steps steps) {
        try {
            db.setAutoCommit(false);
            String problem = steps.run();
            if (problem == null) { db.commit(); return true; }
            db.rollback();
            message(problem);
        } catch (SQLException e) {
            try { db.rollback(); } catch (SQLException ignored) { }
            sqlError(e);
        } finally {
            try { db.setAutoCommit(true); } catch (SQLException ignored) { }
        }
        return false;
    }

    // One INSERT / UPDATE / DELETE. Shows an error and returns false if it failed.
    private boolean save(String sql, String... params) {
        return transaction(() -> { exec(sql, params); return null; });
    }
}

// Additional resources 
// https://jdbc.postgresql.org/documentation/
// https://docs.oracle.com/javase/tutorial/jdbc/basics/index.html
// https://docs.oracle.com/javase/tutorial/jdbc/basics/prepared.html
// https://docs.oracle.com/javase/tutorial/jdbc/basics/transactions.html
// https://docs.oracle.com/javase/tutorial/uiswing/components/tabbedpane.html
// https://docs.oracle.com/javase/tutorial/uiswing/components/table.html
// https://docs.oracle.com/javase/tutorial/uiswing/components/combobox.html
// https://www.postgresql.org/docs/current/ddl-constraints.html
// https://www.postgresql.org/docs/current/indexes.html
// https://www.postgresql.org/docs/current/using-explain.html