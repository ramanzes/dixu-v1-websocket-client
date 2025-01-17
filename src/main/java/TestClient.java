import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import javax.websocket.*;

@ClientEndpoint
public class TestClient {
    private static final int BUFFER_SIZE = 1024; // Размер буфера для частичных сообщений
    private static CountDownLatch latch = new CountDownLatch(1);
    private static final String DEVICEID = "device-123";
    private static final String IPWS = "172.16.42.2";
    private static final String PORTWS = "8080";

    private Session session; // Сохраняем сессию для использования в обработчике сообщений

    @OnOpen
    public void onOpen(Session session) {
        this.session = session; // Сохраняем сессию
        try {
            System.out.println("Connected to server.");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String modifyHtmlPaths(String htmlContent) {
        return htmlContent.replace("href=\"/", "href=\"/p/" + DEVICEID + "/")
                          .replace("src=\"/", "src=\"/p/" + DEVICEID + "/");
    }

    private void logClient(String logs) {
        System.err.print("websocket-client Logs: ");
        System.out.println(logs);
    }

    public void onMessage(String message) {
        logClient("Received message: " + message);

        if (message.startsWith("GET")) {
            // Это запрос к ресурсу
            String resourcePath = message.split(" ")[1]; // Получаем путь к ресурсу
            logClient("onMessage: resourcePath = " + resourcePath);

            // Удаляем префикс /proxy/device-123/
            if (resourcePath.startsWith("/p/" + DEVICEID + "/")) {
                resourcePath = resourcePath.replace("/p/" + DEVICEID + "/", "/");
            }

            try {
                // Запрашиваем ресурс с локального сервера
                byte[] resourceData = fetchResourceFromLocalServer("http://localhost:80" + resourcePath);

                // Формируем HTTP-ответ
                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: " + getContentType(resourcePath) + "\r\n"
                        + "Content-Length: " + resourceData.length + "\r\n"
                        + "\r\n";

                // Отправляем заголовки и тело в бинарном виде
                byte[] headerBytes = httpResponse.getBytes(StandardCharsets.UTF_8);
                byte[] responseBytes = new byte[headerBytes.length + resourceData.length];
                System.arraycopy(headerBytes, 0, responseBytes, 0, headerBytes.length);
                System.arraycopy(resourceData, 0, responseBytes, headerBytes.length, resourceData.length);

                // Отправляем ответ серверу
                sendBinaryMessage(this.session, responseBytes);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            // Это запрос к HTML-странице
            String pageContent = fetchPageFromLocalServer("http://localhost:80");
            pageContent = modifyHtmlPaths(pageContent); // Модифицируем пути

            try {
                logClient("Отправляем страницу на сервер.");

                // Формируем HTTP-ответ с заголовком и телом
                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: text/html\r\n"
                        + "Content-Length: " + pageContent.length() + "\r\n"
                        + "\r\n"
                        + pageContent;

                // Отправляем содержимое страницы через WebSocket в бинарном виде
                sendBinaryMessage(this.session, httpResponse.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @OnClose
    public void onClose(Session session, CloseReason closeReason) {
        logClient("Connection closed: " + closeReason.getReasonPhrase());
    }

    private String fetchPageFromLocalServer(String urlString) {
        StringBuilder content = new StringBuilder();
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");

            BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()));
            String inputLine;
            while ((inputLine = in.readLine()) != null) {
                content.append(inputLine).append("\n");
            }
            in.close();
            connection.disconnect();
        } catch (Exception e) {
            e.printStackTrace();
        }
        return content.toString();
    }

    private byte[] fetchResourceFromLocalServer(String urlString) {
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            try (InputStream inputStream = connection.getInputStream()) {
                byte[] buffer = new byte[1024];
                int bytesRead;
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                }
            }
            return outputStream.toByteArray();
        } catch (Exception e) {
            e.printStackTrace();
            return new byte[0];
        }
    }

    private String getContentType(String resourcePath) {
        if (resourcePath.endsWith(".css")) {
            return "text/css";
        } else if (resourcePath.endsWith(".js")) {
            return "application/javascript";
        } else if (resourcePath.endsWith(".png")) {
            return "image/png";
        } else if (resourcePath.endsWith(".jpg") || resourcePath.endsWith(".jpeg")) {
            return "image/jpeg";
        } else {
            return "application/octet-stream";
        }
    }

    private void sendBinaryMessage(Session session, byte[] data) {
        try {
            int length = data.length;
            int offset = 0;

            while (offset < length) {
                int chunkSize = Math.min(BUFFER_SIZE, length - offset);
                ByteBuffer chunk = ByteBuffer.wrap(data, offset, chunkSize);
                logClient("Отправка части: " + chunkSize + " байт");
                session.getBasicRemote().sendBinary(chunk, false); // Отправляем бинарные данные
                offset += chunkSize;
            }

            logClient("Отправка завершающей части");
            session.getBasicRemote().sendBinary(ByteBuffer.allocate(0), true); // Завершаем отправку
            logClient("завершающая часть отправлена");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static class CustomConfigurator extends ClientEndpointConfig.Configurator {
        @Override
        public void beforeRequest(Map<String, List<String>> headers) {
            headers.put("X-Device-Id", Collections.singletonList(DEVICEID));
        }
    }

    public static void main(String[] args) {
        try {
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();

            // Использование конфигурации
            ClientEndpointConfig config = ClientEndpointConfig.Builder.create()
                    .configurator(new CustomConfigurator())
                    .build();

            // Подключение к серверу
            container.connectToServer(new Endpoint() {
                @Override
                public void onOpen(Session session, EndpointConfig config) {
                    // Передаем управление в TestClient
                    TestClient client = new TestClient();
                    client.onOpen(session);

                    // Регистрируем обработчик сообщений
                    session.addMessageHandler(new MessageHandler.Whole<String>() {
                        @Override
                        public void onMessage(String message) {
                            client.onMessage(message);
                        }
                    });
                }
            }, config, new URI("ws://" + IPWS + ":" + PORTWS + "/ws?deviceId=" + DEVICEID));

            latch.await();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
