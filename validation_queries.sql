-- RecipeFinder - CS 166 Phase 1: Planned Queries on the Sample Data
-- First versions of the queries from our proposal, run on the sample
-- data to show it supports them. User ids are written in directly here;
-- in Phase 2 the Java app will pass them with PreparedStatement (?).
-- brainstormed and debugged test cases with AI help and 

\echo 'Q1 Cook Now for user '
SELECT r.recipe_id, r.name
FROM recipe r
WHERE NOT EXISTS (SELECT * FROM recipe_ingredient ri, ingredient i WHERE ri.ingredient_id = i.ingredient_id AND ri.recipe_id = r.recipe_id AND i.is_common = FALSE AND ri.required_amount_g > (SELECT COALESCE(SUM(p.quantity), 0) FROM pantry p WHERE p.user_id = 1 AND p.ingredient_id = ri.ingredient_id AND p.expiry_date >= CURRENT_DATE))
ORDER BY r.name;

\echo 'Q2 Use It Up (ordering)'
SELECT r.name, COUNT(DISTINCT p.ingredient_id) AS ingredients_expiring_soon
FROM recipe r
JOIN recipe_ingredient ri ON ri.recipe_id = r.recipe_id
LEFT JOIN pantry p ON p.ingredient_id = ri.ingredient_id AND p.user_id = 1 AND p.quantity > 0 AND p.expiry_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 3
WHERE NOT EXISTS (SELECT * FROM recipe_ingredient ri2, ingredient i WHERE ri2.ingredient_id = i.ingredient_id AND ri2.recipe_id = r.recipe_id AND i.is_common = FALSE AND ri2.required_amount_g > (SELECT COALESCE(SUM(p2.quantity), 0) FROM pantry p2 WHERE p2.user_id = 1 AND p2.ingredient_id = ri2.ingredient_id AND p2.expiry_date >= CURRENT_DATE))
GROUP BY r.recipe_id, r.name
ORDER BY ingredients_expiring_soon DESC, r.name;

\echo 'Q3 Expiring Soon'
SELECT u.name AS owner, i.name AS ingredient, p.quantity AS grams_left, s.name AS store, p.expiry_date
FROM pantry p
JOIN users u      ON u.user_id = p.user_id
JOIN ingredient i ON i.ingredient_id = p.ingredient_id
LEFT JOIN store s ON s.store_id = p.store_id
WHERE p.quantity > 0 AND p.expiry_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 3
ORDER BY p.expiry_date, owner;

\echo 'Q4a Spending Report total spent'
SELECT EXTRACT(YEAR FROM p.purchase_date)  AS year, EXTRACT(MONTH FROM p.purchase_date) AS month, s.name AS store, s.address, SUM(p.price) AS total_spent
FROM pantry p
JOIN store s ON s.store_id = p.store_id
GROUP BY year, month, s.store_id, s.name, s.address
ORDER BY year, month, total_spent DESC;

\echo 'Q4b Spending Report total spent per ingredient category'
SELECT EXTRACT(YEAR FROM p.purchase_date)  AS year, EXTRACT(MONTH FROM p.purchase_date) AS month, i.category, SUM(p.price) AS total_spent
FROM pantry p
JOIN ingredient i ON i.ingredient_id = p.ingredient_id
WHERE p.price IS NOT NULL
GROUP BY year, month, i.category
ORDER BY year, month, total_spent DESC;

\echo 'Q5 Top-Rated'
SELECT c.name AS cuisine, r.name, ROUND(AVG(cr.rating), 2) AS avg_rating, COUNT(cr.rating) AS ratings
FROM cooks_rates cr
JOIN recipe r  ON r.recipe_id = cr.recipe_id
JOIN cuisine c ON c.cuisine_id = r.cuisine_id
WHERE cr.rating IS NOT NULL
GROUP BY c.name, r.recipe_id, r.name
HAVING COUNT(cr.rating) >= 2
ORDER BY cuisine, AVG(cr.rating) DESC;

\echo 'Q6 Waste Report: batches that expired before being used up'
SELECT u.name AS owner, i.name AS ingredient, p.quantity AS grams_wasted, p.expiry_date, p.price
FROM pantry p
JOIN users u      ON u.user_id = p.user_id
JOIN ingredient i ON i.ingredient_id = p.ingredient_id
WHERE p.expiry_date < CURRENT_DATE AND p.quantity > 0
ORDER BY p.price DESC;

\echo 'Q7 Never Tried'
SELECT r.name
FROM recipe r
WHERE NOT EXISTS (SELECT * FROM cooks_rates cr JOIN users u ON u.user_id = cr.user_id WHERE cr.recipe_id = r.recipe_id AND u.household_name = (SELECT household_name FROM users WHERE user_id = 1))
ORDER BY r.name;

\echo 'Q8 Almost There'
SELECT r.name AS recipe, i.name AS missing_ingredient, ri.required_amount_g AS grams_needed
FROM recipe r
JOIN recipe_ingredient ri ON ri.recipe_id = r.recipe_id
JOIN ingredient i         ON i.ingredient_id = ri.ingredient_id
WHERE i.is_common = FALSE
  AND ri.required_amount_g > (SELECT COALESCE(SUM(p.quantity), 0)
                              FROM pantry p
                              WHERE p.user_id = 2
                                AND p.ingredient_id = ri.ingredient_id
                                AND p.expiry_date >= CURRENT_DATE)
  AND r.recipe_id IN (
        SELECT ri2.recipe_id
        FROM recipe_ingredient ri2
        JOIN ingredient i2 ON i2.ingredient_id = ri2.ingredient_id
        WHERE i2.is_common = FALSE
          AND ri2.required_amount_g > (SELECT COALESCE(SUM(p2.quantity), 0)
                                       FROM pantry p2
                                       WHERE p2.user_id = 2
                                         AND p2.ingredient_id = ri2.ingredient_id
                                         AND p2.expiry_date >= CURRENT_DATE)
        GROUP BY ri2.recipe_id
        HAVING COUNT(*) BETWEEN 1 AND 2)
ORDER BY r.name, i.name;

\echo 'Q9a Meal Plan'
SELECT pm.planned_date, pm.meal_type, r.name AS recipe
FROM plans_meals pm
JOIN recipe r ON r.recipe_id = pm.recipe_id
WHERE pm.user_id = 1 AND pm.planned_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 7
ORDER BY pm.planned_date, pm.meal_type;

\echo 'Q9b Meal Plan - do not have enough'
SELECT i.name AS ingredient,
       SUM(ri.required_amount_g) AS grams_needed,
       (SELECT COALESCE(SUM(p.quantity), 0)
        FROM pantry p
        WHERE p.user_id = 1
          AND p.ingredient_id = i.ingredient_id
          AND p.expiry_date >= CURRENT_DATE) AS grams_on_hand
FROM plans_meals pm
JOIN recipe_ingredient ri ON ri.recipe_id = pm.recipe_id
JOIN ingredient i         ON i.ingredient_id = ri.ingredient_id
WHERE pm.user_id = 1
  AND pm.planned_date BETWEEN CURRENT_DATE AND CURRENT_DATE + 7
  AND i.is_common = FALSE
GROUP BY i.ingredient_id, i.name
HAVING SUM(ri.required_amount_g) > (SELECT COALESCE(SUM(p.quantity), 0)
                                    FROM pantry p
                                    WHERE p.user_id = 1
                                      AND p.ingredient_id = i.ingredient_id
                                      AND p.expiry_date >= CURRENT_DATE)
ORDER BY i.name;