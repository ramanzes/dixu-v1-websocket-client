#!/usr/bin/env bash
#java -cp target/TestWebSocketClient-1.0-SNAPSHOT-jar-with-dependencies.jar websocket.WebSocketLayer

#запуск с хранилищем сертификата полученное от сервера с паролем
#java -Djavax.net.ssl.trustStore=truststore.jks -Djavax.net.ssl.trustStorePassword=DfdyaIKbJl21FWt7Fq8 -cp target/TestWebSocketClient-1.0-SNAPSHOT-jar-with-dependencies.jar websocket.WebSocketLayer

docker build -t websocket-client-corretto .


# Проверьте содержимое truststore в контейнере
docker run --network=host --rm websocket-client-corretto \
  keytool -list -v -keystore truststore.jks -storepass DfdyaIKbJl21FWt7Fq8

# Используйте абсолютный путь к truststore
docker run --network=host --rm websocket-client-corretto \
  java -Djavax.net.ssl.trustStore=/app/truststore.jks \
  -Djavax.net.ssl.trustStorePassword=DfdyaIKbJl21FWt7Fq8 \
  -jar app.jar websocket.WebSocketLayer


