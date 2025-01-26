import java.util.HashMap;
import java.util.Map;

public class RequestDataService {
    private final Map<String, String> cookiesMap = new HashMap<>(); // Хранилище для кук

    // Метод для извлечения requestId из заголовков
    protected static String extractRequestId(String message) {
        for (String line : message.split("\n")) {
            if (line.startsWith("X-Request-Id:")) {
                return line.substring("X-Request-Id:".length()).trim();
            }
        }
        return null;
    }


    protected void saveCookies(String cookie) {
        // Сохраняем куки в хранилище
        String[] cookieParts = cookie.split(";");
        for (String part : cookieParts) {
            String[] keyValue = part.trim().split("=", 2);
            if (keyValue.length == 2) {
                cookiesMap.put(keyValue[0], keyValue[1]);
            }
        }
    }

    protected String getCookiesForRequest(String resourcePath) {
        // Формируем строку кук для запроса
        StringBuilder cookiesBuilder = new StringBuilder();
        for (Map.Entry<String, String> entry : cookiesMap.entrySet()) {
            cookiesBuilder.append(entry.getKey()).append("=").append(entry.getValue()).append("; ");
        }
        return cookiesBuilder.length() > 0 ? cookiesBuilder.toString() : null;
    }

}
