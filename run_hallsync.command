#!/bin/sh
set -eu
cd "$(dirname "$0")/application"
for tool in java javac mvn; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Install JDK 21 and Apache Maven, then reopen Terminal. Missing: $tool" >&2
        exit 1
    fi
done
echo "Building HallSync. The first build needs internet access."
mvn -B -ntp clean package
exec java -jar target/hallsync.jar
