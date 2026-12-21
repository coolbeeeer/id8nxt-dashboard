#!/bin/bash
# One command to run the whole thing: builds the React frontend,
# copies it into Spring Boot's static folder, then starts the backend.
# Needs Java 21, Maven and Node 18+ on PATH.
set -e
cd "$(dirname "$0")"

echo "building frontend..."
cd frontend
npm install --silent
npm run build --silent
cd ..

echo "copying frontend into backend..."
rm -rf backend/src/main/resources/static
mkdir -p backend/src/main/resources/static
cp -r frontend/dist/* backend/src/main/resources/static/

echo "starting backend on http://localhost:8080 ..."
cd backend
mvn -q spring-boot:run
