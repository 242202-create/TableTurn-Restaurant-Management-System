#!/bin/sh
# Linux / Mac: compile and run TableTurn
cd "$(dirname "$0")"
mkdir -p out
javac -encoding UTF-8 -d out src/main/java/tableturn/*.java || exit 1
java -cp out tableturn.Main "${1:-8080}"
