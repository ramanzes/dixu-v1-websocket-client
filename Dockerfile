FROM amazoncorretto:21

WORKDIR /app

# Копируем JAR и truststore
COPY target/TestWebSocketClient-1.0-SNAPSHOT-jar-with-dependencies.jar /app/app.jar
COPY truststore.jks /app/truststore.jks

# Устанавливаем переменные окружения в образе
ENV TRUSTSTORE_FILE=/app/truststore.jks
ENV TRUSTSTORE_PASSWORD=DfdyaIKbJl21FWt7Fq8
ENV JAVA_OPTS=-Djavax.net.debug=ssl,trustmanager

# Запуск приложения
CMD ["java", \
     "-Djavax.net.ssl.trustStore=${TRUSTSTORE_FILE}", \
     "-Djavax.net.ssl.trustStorePassword=${TRUSTSTORE_PASSWORD}", \
     "${JAVA_OPTS}", \
     "-jar", "app.jar", \
     "websocket.WebSocketLayer"]
