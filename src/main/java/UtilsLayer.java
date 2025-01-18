import javax.websocket.Session;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class UtilsLayer {
    private static final int BUFFER_SIZE = 1024;

    public static void logClient(String logs) {
        System.err.print("websocket-client Logs: ");
//        System.out.println(logs);
        // Получаем стек вызовов
        StackTraceElement[] stackTrace = Thread.currentThread().getStackTrace();

        // Получаем элемент стека, который соответствует методу printWithContext
        StackTraceElement caller = stackTrace[2]; // 0 - это getStackTrace, 1 - printWithContext, 2 - вызывающий метод

        // Получаем информацию о классе и методе
        String className = caller.getClassName();
        String methodName = caller.getMethodName();

        // Выводим сообщение с контекстом
        System.out.println("[" + className + "." + methodName + "] " + logs);
    }

    public static String fetchPageFromLocalServer(String urlString) {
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

    public static byte[] fetchResourceFromLocalServer(String urlString) {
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

    public static String getContentType(String resourcePath) {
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

    public static void sendBinaryMessage(Session session, byte[] data) {
        try {
            int length = data.length;
            int offset = 0;

            while (offset < length) {
                int chunkSize = Math.min(BUFFER_SIZE, length - offset);
                ByteBuffer chunk = ByteBuffer.wrap(data, offset, chunkSize);
                logClient("Отправка части: " + chunkSize + " байт");
                session.getBasicRemote().sendBinary(chunk, false);
                offset += chunkSize;
            }

            logClient("Отправка завершающей части");
            session.getBasicRemote().sendBinary(ByteBuffer.allocate(0), true);
            logClient("завершающая часть отправлена");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}