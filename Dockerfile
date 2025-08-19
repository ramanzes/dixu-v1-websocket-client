# Используем официальный образ Amazon Corretto 21
FROM amazoncorretto:21

# Рабочая директория
WORKDIR /app

# Копируем JAR и truststore
COPY target/TestWebSocketClient-1.0-SNAPSHOT-jar-with-dependencies.jar /app/app.jar
COPY truststore.jks /app/truststore.jks

# Опционально: можно добавить сертификат в системный truststore (если нужно доверять самоподписанным сертификатам)
# COPY server_cert.pem /tmp/server_cert.pem
# RUN keytool -importcert -noprompt -alias server_cert -file /tmp/server_cert.pem \
#     -keystore $JAVA_HOME/lib/security/cacerts -storepass changeit


# Переменные среды (можно переопределить при `docker run`)
ENV TRUSTSTORE_FILE="/app/truststore.jks"
ENV TRUSTSTORE_PASSWORD="DfdyaIKbJl21FWt7Fq8"

# Запуск приложения
CMD ["java", \
     "-Djavax.net.ssl.trustStore=${TRUSTSTORE_FILE}", \
     "-Djavax.net.ssl.trustStorePassword=${TRUSTSTORE_PASSWORD}", \
     "-jar", "app.jar", \
     "websocket.WebSocketLayer"]
