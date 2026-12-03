#!/usr/bin/env bash
set -e
cd "$(dirname "$0")/.."
mkdir -p out
javac -d out $(find microkernel -name '*.java') Main.java frontWeb/FrontServer.java
java -cp out frontweb.FrontServer
