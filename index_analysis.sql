-- CS 166 Phase 2 Indexing and performance analysis::
-- Run on the large database through measure_indexes.sh
-- Each query runs once to warm up, then 3 timed runs. Anything over 60 seconds is cancelled
-- brainstromed how to make with ai - some debugging help
SET statement_timeout = '60s';

\echo 'Without index'
DROP INDEX IF EXISTS idx_pantry_store, idx_pantry_user_expiry, idx_pantry_ingredient, idx_recipe_ingr_ingredient, idx_recipe_cuisine, idx_cooks_rates_recipe;
ANALYZE;
\i index_queries.sql
\i index_queries.sql
\i index_queries.sql
\i index_queries.sql

-- Same six indexes as project_schema.sql
\echo 'With index'
CREATE INDEX idx_pantry_store           ON pantry (store_id);
CREATE INDEX idx_pantry_user_expiry     ON pantry (user_id, expiry_date);
CREATE INDEX idx_pantry_ingredient      ON pantry (ingredient_id);
CREATE INDEX idx_recipe_ingr_ingredient ON recipe_ingredient (ingredient_id);
CREATE INDEX idx_recipe_cuisine         ON recipe (cuisine_id);
CREATE INDEX idx_cooks_rates_recipe     ON cooks_rates (recipe_id);
ANALYZE;
\i index_queries.sql
\i index_queries.sql
\i index_queries.sql
\i index_queries.sql

\echo 'Tradeoff'
SET statement_timeout = 0;

-- Storage: each index and the pantry table
SELECT indexrelname AS index_name, pg_size_pretty(pg_relation_size(indexrelid)) AS size
FROM pg_stat_user_indexes WHERE indexrelname LIKE 'idx_%';
SELECT pg_size_pretty(pg_relation_size('pantry')) AS pantry_table;

-- Inserting 100,000 batches with and without the three pantry indexes (both rolled back)
-- test timings
\timing on
BEGIN;
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
SELECT 2000000 + g, 100, CURRENT_DATE, CURRENT_DATE + 7, 2.00, 1001 + (g % 20000), 1 + (g % 30), 1 + (g % 5)
FROM generate_series(1, 100000) AS g;
ROLLBACK;

BEGIN;
DROP INDEX idx_pantry_user_expiry, idx_pantry_ingredient, idx_pantry_store;
INSERT INTO pantry (item_id, quantity, purchase_date, expiry_date, price, user_id, ingredient_id, store_id)
SELECT 2000000 + g, 100, CURRENT_DATE, CURRENT_DATE + 7, 2.00, 1001 + (g % 20000), 1 + (g % 30), 1 + (g % 5)
FROM generate_series(1, 100000) AS g;
ROLLBACK;
