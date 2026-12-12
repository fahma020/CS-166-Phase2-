#!/bin/bash
# RecipeFinder: build the database, compile, and run the app.
# Change DB_NAME / DB_USER if your PostgreSQL setup is different
# helped used ai to add this for a simple start process instead of entering several commands
set -e
cd "$(dirname "$0")"

DB_NAME="${DB_NAME:-recipefinder}"
DB_USER="${DB_USER:-$(whoami)}"
CP=".:lib/postgresql-42.7.4.jar"
export PGOPTIONS="--client-min-messages=warning"  

setup() {
    echo "== Creating database $DB_NAME (old data is replaced) =="
    dropdb   -U "$DB_USER" --if-exists "$DB_NAME"
    createdb -U "$DB_USER" "$DB_NAME"
    psql -U "$DB_USER" -d "$DB_NAME" -q -v ON_ERROR_STOP=1 -f project_schema.sql
    psql -U "$DB_USER" -d "$DB_NAME" -q -v ON_ERROR_STOP=1 -f sample_data.sql
    echo "== Database ready =="
}

build() {
    echo "== Compiling RecipeFinder.java =="
    javac -cp "$CP" RecipeFinder.java
}

run() {
    echo "== Starting RecipeFinder (close the window to stop) =="
    java -cp "$CP" RecipeFinder
}

case "${1:-all}" in
    setup) setup ;;
    build) build ;;
    run)   run ;;
    all)   setup; build; run ;;
    *)     echo "Usage: ./compile.sh [setup|build|run]"; exit 1 ;;
esac