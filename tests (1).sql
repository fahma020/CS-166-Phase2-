-- CS 166 Phase 1: Constraint Tests
--
-- Run after project_schema.sql and sample_data.sql, WITHOUT ON_ERROR_STOP,
-- so psql keeps going after each expected error:
--     psql -d cs166 -f tests.sql
--
-- Part 1: each statement breaks a rule and SHOULD FAIL with an ERROR.
--         Because each one fails, none of them change the data.
-- Part 2: business-rule views SHOULD return 0 rows on the sample data.
-- Part 3: valid changes that SHOULD SUCCEED, run inside a transaction
--         that is rolled back at the end so the sample data is unchanged.
-- Test rows use ids in the 900s so they never clash with the sample data.

\echo '================ PART 1: invalid changes (each should ERROR) ================'

-- ---------- CHECK constraints ----------
\echo 'T1  CHECK: negative pantry quantity'
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
VALUES (901, -50, CURRENT_DATE, CURRENT_DATE + 5, 1.99, 1, 5, 1);

\echo 'T2  CHECK: negative price'
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
VALUES (902, 100, CURRENT_DATE, CURRENT_DATE + 5, -1.00, 1, 5, 1);

\echo 'T3  CHECK: expiry date before purchase date'
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
VALUES (903, 100, CURRENT_DATE, CURRENT_DATE - 1, 1.99, 1, 5, 1);

\echo 'T4  CHECK: prep time of 0 minutes'
UPDATE recipe SET prep_minutes = 0 WHERE recipe_id = 1;

\echo 'T5  CHECK: 0 servings'
UPDATE recipe SET servings = 0 WHERE recipe_id = 1;

\echo 'T6  CHECK: required amount of 0 grams'
UPDATE recipe_ingredient SET required_amount_g = 0 WHERE recipe_id = 1 AND ingredient_id = 8;

\echo 'T7  CHECK: negative typical store price'
UPDATE store_ingredient SET typical_price = -2.00 WHERE store_id = 1 AND ingredient_id = 5;

\echo 'T8  CHECK: ingredient category not in the allowed list'
INSERT INTO ingredient (ingredient_id, name, category, is_common, amount_g) VALUES (901, 'Paprika', 'seasoning', FALSE, 50);

\echo 'T9  CHECK: meal type not in the allowed list'
INSERT INTO plans_meals (user_id, recipe_id, planned_date, meal_type) VALUES (2, 3, CURRENT_DATE + 4, 'brunch');

\echo 'T10 CHECK: rating outside 1-5'
UPDATE cooks_rates SET rating = 6 WHERE user_id = 1 AND recipe_id = 1;

-- ---------- NOT NULL ----------
\echo 'T11 NOT NULL: recipe with no cuisine (Belongs To is mandatory)'
INSERT INTO recipe (recipe_id, name, instructions, prep_minutes, servings, is_vegetarian, cuisine_id, creator_id)
VALUES (901, 'Mystery Dish', 'Cook it.', 10, 1, FALSE, NULL, 1);

\echo 'T12 NOT NULL: recipe with no creator (creates is mandatory)'
INSERT INTO recipe (recipe_id, name, instructions, prep_minutes, servings, is_vegetarian, cuisine_id, creator_id)
VALUES (902, 'Mystery Dish', 'Cook it.', 10, 1, FALSE, 1, NULL);

\echo 'T13 NOT NULL: pantry item with no owner (owns is mandatory)'
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
VALUES (904, 100, CURRENT_DATE, CURRENT_DATE + 5, 1.99, NULL, 5, 1);

\echo 'T14 NOT NULL: primary key value missing'
INSERT INTO cuisine (cuisine_id, name) VALUES (NULL, 'Thai');

-- ---------- UNIQUE / alternate keys ----------
\echo 'T15 UNIQUE: duplicate user email'
INSERT INTO users (user_id, name, email, is_vegetarian) VALUES (901, 'Alex Copy', 'alex.kim@example.edu', FALSE);

\echo 'T16 UNIQUE: duplicate cuisine name'
INSERT INTO cuisine (cuisine_id, name) VALUES (901, 'Italian');

\echo 'T17 UNIQUE: duplicate ingredient name'
INSERT INTO ingredient (ingredient_id, name, category, is_common, amount_g) VALUES (902, 'Garlic', 'produce', FALSE, 50);

\echo 'T18 UNIQUE: duplicate store (same name AND address)'
INSERT INTO store (store_id, name, address) VALUES (901, 'Costco', '400 Iowa Ave, Riverside, CA');

-- ---------- PRIMARY KEYS ----------
\echo 'T19 PRIMARY KEY: reuse an existing user id'
INSERT INTO users (user_id, name, email, is_vegetarian) VALUES (1, 'New Person', 'new.person@example.edu', FALSE);

\echo 'T20 PRIMARY KEY: same ingredient listed twice in one recipe'
INSERT INTO recipe_ingredient (recipe_id, ingredient_id, required_amount_g) VALUES (1, 8, 100);

\echo 'T21 PRIMARY KEY: same user and recipe recorded twice in cooks_rates'
INSERT INTO cooks_rates (user_id, recipe_id, rating, cooked_date) VALUES (1, 1, 4, CURRENT_DATE);

\echo 'T22 PRIMARY KEY: identical meal plan entry'
INSERT INTO plans_meals (user_id, recipe_id, planned_date, meal_type) VALUES (1, 2, CURRENT_DATE + 1, 'dinner');

-- ---------- FOREIGN KEYS ----------
\echo 'T23 FOREIGN KEY: pantry item for an ingredient that does not exist'
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
VALUES (905, 100, CURRENT_DATE, CURRENT_DATE + 5, 1.99, 1, 999, 1);

\echo 'T24 FOREIGN KEY: plan a recipe that does not exist'
INSERT INTO plans_meals (user_id, recipe_id, planned_date, meal_type) VALUES (1, 999, CURRENT_DATE + 1, 'lunch');

\echo 'T25 ON DELETE NO ACTION: delete a cuisine that still has recipes'
DELETE FROM cuisine WHERE name = 'Italian';

\echo 'T26 ON DELETE NO ACTION: delete an ingredient still used in pantries and recipes'
DELETE FROM ingredient WHERE name = 'Garlic';

\echo 'T27 ON DELETE NO ACTION: delete a user who created recipes'
DELETE FROM users WHERE user_id = 1;


\echo ''
\echo '================ PART 2: business-rule views (each should return 0 rows) ================'

\echo 'R1  No vegetarian recipe uses meat or seafood'
SELECT * FROM veg_rule_violations;

\echo 'R2  Every recipe uses at least one ingredient'
SELECT * FROM recipes_without_ingredients;


\echo ''
\echo '================ PART 3: valid changes (each should SUCCEED) ================'
BEGIN;

\echo 'V1  A new recipe with its ingredients is accepted'
INSERT INTO recipe (recipe_id, name, instructions, prep_minutes, servings, is_vegetarian, cuisine_id, creator_id)
VALUES (100, 'Lemon Rice', 'Cook rice; stir in lemon and salt.', 20, 2, TRUE, 3, 6);
INSERT INTO recipe_ingredient (recipe_id, ingredient_id, required_amount_g) VALUES (100, 9, 200), (100, 1, 3);

\echo 'V2  Same store name at a different address is allowed'
INSERT INTO store (store_id, name, address) VALUES (900, 'Costco', '900 Main St, Corona, CA');

\echo 'V3  A pantry batch with no store (Bought_At is optional)'
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
VALUES (900, 200, CURRENT_DATE, CURRENT_DATE + 7, NULL, 6, 9, NULL);

\echo 'V4  ON DELETE SET NULL: delete store 2; its pantry batches keep existing with store_id NULL'
SELECT COUNT(*) AS batches_from_store_2 FROM pantry WHERE store_id = 2;
DELETE FROM store WHERE store_id = 2;
SELECT COUNT(*) AS batches_with_no_store FROM pantry WHERE store_id IS NULL;

\echo 'V5  ON DELETE CASCADE: delete user 6 (Taylor); their pantry batch goes too'
SELECT COUNT(*) AS taylor_pantry_before FROM pantry WHERE user_id = 6;
DELETE FROM recipe WHERE recipe_id = 100;   -- Taylor created it; NO ACTION would block the delete
DELETE FROM users WHERE user_id = 6;
SELECT COUNT(*) AS taylor_pantry_after FROM pantry WHERE user_id = 6;

\echo 'V6  A batch used down to 0 grams is allowed (kept for spending history)'
UPDATE pantry SET quantity = 0 WHERE item_id = 1;

\echo 'V7  A cooked recipe with no rating yet is allowed'
INSERT INTO cooks_rates (user_id, recipe_id, rating, cooked_date) VALUES (3, 2, NULL, CURRENT_DATE);

\echo 'V8  The rule view catches chicken added to a vegetarian recipe (should show 1 row)'
INSERT INTO recipe_ingredient (recipe_id, ingredient_id, required_amount_g) VALUES (1, 10, 200);
SELECT * FROM veg_rule_violations;

\echo 'V9  The rule view catches a recipe with no ingredients (should show 1 row)'
INSERT INTO recipe (recipe_id, name, instructions, prep_minutes, servings, is_vegetarian, cuisine_id, creator_id)
VALUES (101, 'Empty Recipe', 'Nothing to cook.', 5, 1, TRUE, 5, 2);
SELECT * FROM recipes_without_ingredients;

ROLLBACK;

\echo ''
\echo 'Row counts after the tests (should match the sample data: 6, 12, 37, 5):'
SELECT (SELECT COUNT(*) FROM users)  AS users,
       (SELECT COUNT(*) FROM recipe) AS recipes,
       (SELECT COUNT(*) FROM pantry) AS pantry_items,
       (SELECT COUNT(*) FROM store)  AS stores;
