-- CS 166 Phase 1 Part C::
-- Drop Tables if already made 
DROP TABLE IF EXISTS plans_meals       CASCADE;
DROP TABLE IF EXISTS cooks_rates       CASCADE;
DROP TABLE IF EXISTS store_ingredient  CASCADE;
DROP TABLE IF EXISTS recipe_ingredient CASCADE;
DROP TABLE IF EXISTS pantry            CASCADE;
DROP TABLE IF EXISTS recipe            CASCADE;
DROP TABLE IF EXISTS ingredient        CASCADE;
DROP TABLE IF EXISTS store             CASCADE;
DROP TABLE IF EXISTS cuisine           CASCADE;
DROP TABLE IF EXISTS users             CASCADE;

-- Entity tables::
-- Users
CREATE TABLE users (
    user_id         INTEGER      PRIMARY KEY,
    name            VARCHAR(100) NOT NULL,
    email           VARCHAR(255) NOT NULL UNIQUE,
    is_vegetarian   BOOLEAN      NOT NULL,
    household_name  VARCHAR(100)
);

-- Cuisine
CREATE TABLE cuisine (
    cuisine_id  INTEGER     PRIMARY KEY,
    name        VARCHAR(50) NOT NULL UNIQUE
);

-- Store
CREATE TABLE store (
    store_id  INTEGER      PRIMARY KEY,
    name      VARCHAR(100) NOT NULL,
    address   VARCHAR(255) NOT NULL,
    UNIQUE (name, address)
);

-- Ingredient
CREATE TABLE ingredient (
    ingredient_id  INTEGER      PRIMARY KEY,
    name           VARCHAR(100) NOT NULL UNIQUE,
    category       VARCHAR(20)  NOT NULL
                   CHECK (category IN ('produce', 'dairy', 'meat', 'seafood', 'grain','canned', 'spice', 'condiment', 'baking', 'other')),
    is_common      BOOLEAN      NOT NULL,
    amount_g       NUMERIC(10,2) CHECK (amount_g > 0)
);

-- Recipe
CREATE TABLE recipe (
    recipe_id      INTEGER      PRIMARY KEY,
    name           VARCHAR(200) NOT NULL,
    instructions   TEXT         NOT NULL,
    prep_minutes   INTEGER      CHECK (prep_minutes > 0),
    servings       INTEGER      CHECK (servings > 0),
    is_vegetarian  BOOLEAN      NOT NULL,
    cuisine_id     INTEGER      NOT NULL
                   REFERENCES cuisine (cuisine_id) ON DELETE NO ACTION,
    creator_id     INTEGER      NOT NULL
                   REFERENCES users (user_id) ON DELETE NO ACTION
);

-- Pantry
CREATE TABLE pantry (
    item_id        INTEGER       PRIMARY KEY,
    quantity       NUMERIC(10,2) NOT NULL CHECK (quantity >= 0),   -- grams left
    purchase_date  DATE          NOT NULL,
    expiry_date    DATE          NOT NULL,
    price          NUMERIC(8,2)  CHECK (price >= 0),
    user_id        INTEGER       NOT NULL
                   REFERENCES users (user_id) ON DELETE CASCADE,
    ingredient_id  INTEGER       NOT NULL
                   REFERENCES ingredient (ingredient_id) ON DELETE NO ACTION,
    store_id       INTEGER
                   REFERENCES store (store_id) ON DELETE SET NULL,
    CHECK (expiry_date >= purchase_date)
);

-- Relationship tables::
-- Used In (Recipe M:N Ingredient)
CREATE TABLE recipe_ingredient (
    recipe_id          INTEGER       NOT NULL
                       REFERENCES recipe (recipe_id) ON DELETE CASCADE,
    ingredient_id      INTEGER       NOT NULL
                       REFERENCES ingredient (ingredient_id) ON DELETE NO ACTION,
    required_amount_g  NUMERIC(10,2) NOT NULL CHECK (required_amount_g > 0),
    PRIMARY KEY (recipe_id, ingredient_id)
);

-- available_at (Store M:N Ingredient)
CREATE TABLE store_ingredient (
    store_id       INTEGER      NOT NULL
                   REFERENCES store (store_id) ON DELETE CASCADE,
    ingredient_id  INTEGER      NOT NULL
                   REFERENCES ingredient (ingredient_id) ON DELETE CASCADE,
    typical_price  NUMERIC(8,2) CHECK (typical_price >= 0),
    PRIMARY KEY (store_id, ingredient_id)
);

-- cooks_rates (User M:N Recipe)
-- rating may be NULL: the user cooked the recipe but has not rated it yet.
CREATE TABLE cooks_rates (
    user_id     INTEGER  NOT NULL REFERENCES users (user_id)    ON DELETE CASCADE,
    recipe_id   INTEGER  NOT NULL REFERENCES recipe (recipe_id) ON DELETE CASCADE,
    rating      SMALLINT CHECK (rating BETWEEN 1 AND 5),
    cooked_date DATE     NOT NULL,
    PRIMARY KEY (user_id, recipe_id)
);

-- plans_meals (User M:N Recipe)
CREATE TABLE plans_meals (
    user_id       INTEGER     NOT NULL REFERENCES users (user_id)    ON DELETE CASCADE,
    recipe_id     INTEGER     NOT NULL REFERENCES recipe (recipe_id) ON DELETE CASCADE,
    planned_date  DATE        NOT NULL,
    meal_type     VARCHAR(10) NOT NULL
                  CHECK (meal_type IN ('breakfast', 'lunch', 'dinner', 'snack')),
    PRIMARY KEY (user_id, recipe_id, planned_date, meal_type)
);


-- Business rules that CHECK / FOREIGN KEY cannot express::
-- Using create view to check - can also use trigger ?
-- Rule 1: a vegetarian recipe cannot use a meat or seafood ingredient.
CREATE VIEW veg_rule_violations AS
SELECT r.recipe_id, r.name AS recipe, i.name AS ingredient
FROM   recipe r, recipe_ingredient ri, ingredient i
WHERE  r.recipe_id = ri.recipe_id
  AND  ri.ingredient_id = i.ingredient_id
  AND  r.is_vegetarian = TRUE
  AND  i.category IN ('meat', 'seafood');

-- Rule 2: every recipe uses at least one ingredient (total participation of Recipe in Used In).
CREATE VIEW recipes_without_ingredients AS
SELECT r.recipe_id, r.name
FROM   recipe r
WHERE  NOT EXISTS (SELECT * FROM   recipe_ingredient ri WHERE  ri.recipe_id = r.recipe_id);

-- Indexes::
-- Spending grouped by store.
CREATE INDEX idx_pantry_store ON pantry (store_id);

-- Cook Now, Use It Up, Expiring Soon and Waste Report all look up one user and filter based on pantry expiration dates.
CREATE INDEX idx_pantry_user_expiry   ON pantry (user_id, expiry_date);

-- Joins from pantry to ingredient 
CREATE INDEX idx_pantry_ingredient    ON pantry (ingredient_id);

-- Which recipes use ingredient?
CREATE INDEX idx_recipe_ingr_ingredient ON recipe_ingredient (ingredient_id);

-- Browsing/grouping recipes by cuisine.
CREATE INDEX idx_recipe_cuisine       ON recipe (cuisine_id);

-- Never Tried and most-cooked queries look up cooks_rates by recipe.
CREATE INDEX idx_cooks_rates_recipe   ON cooks_rates (recipe_id);
