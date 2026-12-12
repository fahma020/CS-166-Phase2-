-- CS 166 Phase 2 Queries timed for indexing::
-- Same queries as RecipeFinder.java with ? filled in as user 1500
-- Makes use of EXPLAIN ANALYZE for understanding

\echo 'Pantry Search'
EXPLAIN ANALYZE
SELECT p.item_id, i.name, p.quantity, p.purchase_date, p.expiry_date, p.expiry_date - CURRENT_DATE, p.price, s.name
FROM pantry p JOIN ingredient i ON i.ingredient_id = p.ingredient_id
LEFT JOIN store s ON s.store_id = p.store_id
WHERE p.user_id = 1500 AND LOWER(i.name) LIKE LOWER('%%') ORDER BY p.expiry_date;

\echo 'Cook now'
EXPLAIN ANALYZE
SELECT r.recipe_id, r.name, r.prep_minutes FROM recipe r
WHERE NOT EXISTS (
  SELECT * FROM recipe_ingredient ri JOIN ingredient i ON i.ingredient_id = ri.ingredient_id
  WHERE ri.recipe_id = r.recipe_id AND i.is_common = FALSE
  AND ri.required_amount_g > (SELECT COALESCE(SUM(p.quantity), 0) FROM pantry p
      WHERE p.user_id = 1500 AND p.ingredient_id = ri.ingredient_id AND p.expiry_date >= CURRENT_DATE))
ORDER BY r.name;


\echo 'Expiring soon'
EXPLAIN ANALYZE
SELECT u.name, i.name, p.quantity, p.expiry_date, s.name
FROM pantry p JOIN users u ON u.user_id = p.user_id
JOIN ingredient i ON i.ingredient_id = p.ingredient_id
LEFT JOIN store s ON s.store_id = p.store_id
WHERE p.user_id IN (SELECT m.user_id FROM users m WHERE m.user_id = 1500 OR m.household_name = (SELECT household_name FROM users WHERE user_id = 1500))
AND p.quantity > 0 AND p.expiry_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 3
ORDER BY p.expiry_date, u.name;

-- Original version: user OR household in one WHERE
\echo 'Expiring soon (original)'
EXPLAIN ANALYZE
SELECT u.name, i.name, p.quantity, p.expiry_date, s.name
FROM pantry p JOIN users u ON u.user_id = p.user_id
JOIN ingredient i ON i.ingredient_id = p.ingredient_id
LEFT JOIN store s ON s.store_id = p.store_id
WHERE (p.user_id = 1500 OR u.household_name = (SELECT household_name FROM users WHERE user_id = 1500))
AND p.quantity > 0 AND p.expiry_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 3
ORDER BY p.expiry_date, u.name;

\echo 'Spend by store'
EXPLAIN ANALYZE
SELECT EXTRACT(YEAR FROM p.purchase_date), EXTRACT(MONTH FROM p.purchase_date), s.name, s.address, COUNT(*), SUM(p.price)
FROM pantry p JOIN store s ON s.store_id = p.store_id WHERE p.user_id = 1500
GROUP BY EXTRACT(YEAR FROM p.purchase_date), EXTRACT(MONTH FROM p.purchase_date), s.store_id, s.name, s.address
ORDER BY 1, 2, 6 DESC;

\echo 'never tried'
EXPLAIN ANALYZE
SELECT r.recipe_id, r.name, c.name FROM recipe r JOIN cuisine c ON c.cuisine_id = r.cuisine_id
WHERE NOT EXISTS (
  SELECT * FROM cooks_rates cr JOIN users u ON u.user_id = cr.user_id
  WHERE cr.recipe_id = r.recipe_id
  AND (u.user_id = 1500 OR u.household_name = (SELECT household_name FROM users WHERE user_id = 1500)))
ORDER BY r.name LIMIT 200;

-- Searching "pasta" -  no filters
\echo 'Recipe search'
EXPLAIN ANALYZE
SELECT r.recipe_id, r.name, c.name, r.prep_minutes, r.servings, r.is_vegetarian, u.name
FROM recipe r JOIN cuisine c ON c.cuisine_id = r.cuisine_id
JOIN users u ON u.user_id = r.creator_id
WHERE LOWER(r.name || ' ' || c.name) LIKE LOWER('%pasta%')
AND COALESCE(r.prep_minutes, 0) <= COALESCE(NULL::integer, 100000)
AND (r.is_vegetarian = TRUE OR FALSE = FALSE)
ORDER BY r.name LIMIT 200;
