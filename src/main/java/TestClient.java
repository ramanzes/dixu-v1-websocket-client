import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import javax.websocket.*;

@ClientEndpoint
public class TestClient {
    private static final int BUFFER_SIZE = 1024; // Размер буфера для частичных сообщений
    private static CountDownLatch latch = new CountDownLatch(1);

    @OnOpen
    public void onOpen(Session session) {
        try {
            System.out.println("Connected to server.");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        System.out.println("Received message: " + message);

        if (message.startsWith("GET")) {
            // Это запрос к ресурсу
            String resourcePath = message.split(" ")[1]; // Получаем путь к ресурсу
            try {
                // Запрашиваем ресурс с локального сервера
                byte[] resourceData = fetchResourceFromLocalServer("http://localhost:80" + resourcePath);

                // Формируем HTTP-ответ
                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: " + getContentType(resourcePath) + "\r\n"
                        + "Content-Length: " + resourceData.length + "\r\n"
                        + "\r\n"
                        + new String(resourceData, StandardCharsets.UTF_8);

                // Отправляем ответ серверу
                session.getBasicRemote().sendText(httpResponse);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            // Это запрос к HTML-странице
            String pageContent = fetchPageFromLocalServer("http://localhost:80");
            try {
                System.out.println("Отправляем страницу на сервер.");

                // Формируем HTTP-ответ с заголовком и телом
                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: text/html\r\n"
                        + "Content-Length: " + pageContent.length() + "\r\n"
                        + "\r\n"
                        + pageContent;

                // Отправляем содержимое страницы через WebSocket по частям
                sendMessageInParts(session, httpResponse);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @OnClose
    public void onClose(Session session, CloseReason closeReason) {
        System.out.println("Connection closed: " + closeReason.getReasonPhrase());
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

    private void sendMessageInParts(Session session, String message) {
        try {
            byte[] data = message.getBytes(StandardCharsets.UTF_8);
            int length = data.length;
            int offset = 0;

            while (offset < length) {
                int chunkSize = Math.min(BUFFER_SIZE, length - offset);
                ByteBuffer chunk = ByteBuffer.wrap(data, offset, chunkSize);
                System.out.println("Отправка части: " + chunkSize + " байт");
                session.getBasicRemote().sendBinary(chunk, false); // Отправляем бинарные данные
                offset += chunkSize;
            }

            System.out.println("Отправка завершающей части");
            session.getBasicRemote().sendBinary(ByteBuffer.allocate(0), true); // Завершаем отправку
            System.out.println("завершающая часть отправлена");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        try {
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            container.connectToServer(TestClient.class, new URI("ws://172.16.42.2:8080/ws?deviceId=device-123"));
            latch.await();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
