#!/usr/bin/env ash
mvn clean package
./startJavaTestClient.sh
#java -cp target/TestWebSocketClient-1.0-SNAPSHOT-jar-with-dependencies.jar TestClient
