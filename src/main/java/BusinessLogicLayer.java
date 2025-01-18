import javax.websocket.Session;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class BusinessLogicLayer {
    private static final String DEVICEID = "device-123";

    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server.");
     //   System.out.println("Connected to server.");
    }

    public void onMessage(String message, Session session) {
        UtilsLayer.logClient("Received message: " + message);

        if (message.startsWith("GET")) {
            String resourcePath = message.split(" ")[1];
            UtilsLayer.logClient("onMessage: resourcePath = " + resourcePath);

            if (resourcePath.startsWith("/p/" + DEVICEID + "/")) {
                resourcePath = resourcePath.replace("/p/" + DEVICEID + "/", "/");
            }

            try {
                byte[] resourceData = fetchResourceFromLocalServer("http://localhost:80" + resourcePath);
                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: " + getContentType(resourcePath) + "\r\n"
                        + "Content-Length: " + resourceData.length + "\r\n"
                        + "\r\n";

                byte[] headerBytes = httpResponse.getBytes(StandardCharsets.UTF_8);
                byte[] responseBytes = new byte[headerBytes.length + resourceData.length];
                System.arraycopy(headerBytes, 0, responseBytes, 0, headerBytes.length);
                System.arraycopy(resourceData, 0, responseBytes, headerBytes.length, resourceData.length);

                UtilsLayer.sendBinaryMessage(session, responseBytes);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            String pageContent = fetchPageFromLocalServer("http://localhost:80");
            pageContent = modifyHtmlPaths(pageContent);

            try {
                UtilsLayer.logClient("Отправляем страницу на сервер.");

                String httpResponse = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: text/html\r\n"
                        + "Content-Length: " + pageContent.length() + "\r\n"
                        + "\r\n"
                        + pageContent;

                UtilsLayer.sendBinaryMessage(session, httpResponse.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private String modifyHtmlPaths(String htmlContent) {
        return htmlContent.replace("href=\"/", "href=\"/p/" + DEVICEID + "/")
                .replace("src=\"/", "src=\"/p/" + DEVICEID + "/");
    }

    private String fetchPageFromLocalServer(String urlString) {
        return UtilsLayer.fetchPageFromLocalServer(urlString);
    }

    private byte[] fetchResourceFromLocalServer(String urlString) {
        return UtilsLayer.fetchResourceFromLocalServer(urlString);
    }

    private String getContentType(String resourcePath) {
        return UtilsLayer.getContentType(resourcePath);
    }
}