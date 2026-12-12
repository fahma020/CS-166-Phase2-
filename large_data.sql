-- CS 166 Phase 2 Large dataset for indexing::
-- Run on a separate database after project_schema.sql and sample_data.sql
-- 20,000 users, 20,000 recipes, 120,000 recipe ingredients, 1,000,000 pantry batches, 200,000 ratings - AI help
-- help test large DB data and such
BEGIN;

-- Users in households of 4, every 5th user is vegetarian
INSERT INTO users (user_id, name, email, is_vegetarian, household_name)
SELECT 1000 + g, 'Test User ' || g, 'user' || g || '@test.example.edu',(g % 5 = 0), 'Household ' || ((g - 1) / 4 + 1)
FROM generate_series(1, 20000) AS g;

-- Recipes spread over the 6 cuisines, none vegetarian so the veg rule view stays empty
INSERT INTO recipe (recipe_id, name, instructions, prep_minutes, servings, is_vegetarian, cuisine_id, creator_id)
SELECT 1000 + g, 'Test Recipe ' || g, 'Generated test recipe.', 10 + (g % 50), 1 + (g % 6), FALSE, 1 + (g % 6), 1000 + g
FROM generate_series(1, 20000) AS g;

-- 6 different ingredients per recipe
INSERT INTO recipe_ingredient (recipe_id, ingredient_id, required_amount_g)
SELECT 1000 + g, 1 + ((g * 7 + k * 5) % 30), 10 + ((g + k) % 400)
FROM generate_series(1, 20000) AS g, generate_series(0, 5) AS k;

-- Pantry batches bought in the last year, expiring 1-60 days later, 10% with no store
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
SELECT 1000 + g, ROUND((random() * 1000)::numeric, 2),
       CURRENT_DATE - (g % 365), CURRENT_DATE - (g % 365) + (1 + (g % 60)),
       ROUND((0.5 + random() * 15)::numeric, 2),
       1001 + (g % 20000), 1 + ((g * 13) % 30),
       CASE WHEN g % 10 = 0 THEN NULL ELSE 1 + (g % 5) END
FROM generate_series(1, 1000000) AS g;

-- Ratings, no user rates the same recipe twice
INSERT INTO cooks_rates (user_id, recipe_id, rating, cooked_date)
SELECT 1001 + (g % 20000), 1001 + (((g % 20000) + (g / 20000) * 1237) % 20000), 1 + (g % 5), CURRENT_DATE - (g % 200)
FROM generate_series(0, 199999) AS g;

COMMIT;
ANALYZE;
