# Сохраните следующий скрипт как get-certificate.sh
#!/bin/bash
#
#

# Запустите скрипт с параметрами из вашего config.properties
IPWS=localhost PORTWS=8443 

echo | openssl s_client -servername ${IPWS} -connect ${IPWS}:${PORTWS} 2>&1 | sed -- '/-BEGIN CERTIFICATE-/,/-END CERTIFICATE-/!d' > server.crt


keytool -import -alias websocket-server \
  -keystore truststore.jks \
  -storepass DfdyaIKbJl21FWt7Fq8 \
  -file server.crt
