package services;

import com.google.gson.JsonObject;
import repository.UsersSessionManager;
import utils.HttpUtils;
import utils.UtilsLayer;

import javax.websocket.Session;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

//public class ResponseDataService {
//    private final HashMap<String,String> responseHeaders = new HashMap<>();
//
//    public void addRespHeaders(String cookie){
//        this.responseHeaders.put("Set-Cookie",cookie);
//    }

    // Вспомогательный класс для хранения HTTP-ответа
    public  class HttpResponse {
        private final int statusCode;
        private final Map<String, String> headers;
        private final Object body; // Может быть String или byte[]
        private InputStream bodyStream; // Поток для чтения тела ответа

//        public services.HttpResponse(int statusCode, Map<String, String> headers, Object body) {
//            this.statusCode = statusCode;
//            this.headers = headers;
//            this.body = body;
//        }


        //объекты создаются на основании заголовков, сразу в конструкторе для текстовых ответов
        public HttpResponse(int statusCode, Map<String, String> headers, String body) {
            this.statusCode = statusCode;
            this.headers = headers;
            this.body = body;
        }

        //объекты создаются на основании заголовков, сразу в конструкторе для бинарных ответов
        public HttpResponse(int statusCode, Map<String, String> headers, byte[] body) {
            this.statusCode = statusCode;
            this.headers = headers;
            this.body = body;
        }

//        public services.HttpResponse(int statusCode, Map<String, String> headers, Object body, InputStream bodyStream) {
//            this.statusCode = statusCode;
//            this.headers = headers;
//            this.body = body;
//            this.bodyStream = bodyStream;
//        }



//        public InputStream getBodyAsStream() {
//
//            if (bodyStream != null) {
//                return bodyStream;
//            } else if (body instanceof byte[]) {
//                return new ByteArrayInputStream((byte[]) body);
//            } else if (body instanceof String) {
//                return new ByteArrayInputStream(((String) body).getBytes(StandardCharsets.UTF_8));
//            }
//            return null;
//        }
//
        protected static boolean isTextResponse(String contentType) {
//            String contentType = this.headers.get("Content-Type");
            // Проверяем, текстовые ли это данные
            boolean isTextResponse = contentType != null && contentType.startsWith("text/") ||
                    contentType != null && contentType.contains("javascript") ||
                    contentType != null && contentType.contains("json") ||
                    contentType != null && contentType.contains("xml");
            UtilsLayer.logClient("Контент тип ресурса определены как Текстовые данные? = ["+isTextResponse+"]", true);
            return isTextResponse;
        }


        //здесь и заголовки и данные едины для текстовых сообщений. для бинарных этим методом мы отправляем только заголовки. связать их можно будет только по requestId
        public static void sendTextMessage(Session session, String requestId, String message) {
            synchronized (session) { // Синхронизация на уровне сессии. Это гарантирует, что все операции, связанные с одной сессией, выполняются последовательно.
                try {
                    //            logClient("Отправка текстового сообщения для запроса [" + requestId + "]");

                    int length = message.length();
                    int offset = 0;


                    // Извлекаем заголовки для логирования
                    String headers = "";
                    int index = message.indexOf("\r\n\r\n");
                    if (index != -1) {
                        headers = message.substring(0, index);


                    } else {
                        UtilsLayer.logClient("заголовки на отправку на прокси!!! неверный формат", true);
                    }

                    //полное сырое сообщение(с заголовками) отправляем частями по сокету в json формате
                    while (offset < length) {
                        int chunkSize = Math.min(UtilsLayer.BUFFER_SIZE, length - offset);

                        String chunk = message.substring(offset, offset + chunkSize);
                        boolean isLast = (offset + chunkSize >= length);

                        // Формируем JSON-объект для отправки
                        JsonObject json = new JsonObject();
                        json.addProperty("requestId", requestId);
                        json.addProperty("data", chunk);
                        json.addProperty("isLast", isLast);

                        // Преобразуем объект в строку JSON
                        String jsonChunk = json.toString();

                        // Отправляем часть сообщения
                        session.getBasicRemote().sendText(jsonChunk);
//                    utils.UtilsLayer.logClient("Отправка части для запроса [" + requestId + "]: " + chunkSize + " символов",true);

                        offset += chunkSize;
                    }

                    UtilsLayer.logClient("Текстовое сообщение для запроса [" + requestId + "] отправлено полностью", true);
//                utils.UtilsLayer.logClient(" с такими заголовками:"+headers,true);

                } catch (Exception e) {
                    UtilsLayer.logClient("Ошибка при отправке текстового сообщения для запроса [" + requestId + "]: " + e.getMessage());
                    e.printStackTrace();
                }
            }
        }

        private static String calculateHash(byte[] data) {
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                byte[] hash = digest.digest(data);
                return Base64.getEncoder().encodeToString(hash);
            } catch (Exception e) {
                return "Ошибка вычисления хэша";
            }
        }

        // requestId в начало данных. первые байты содержат requestId (UUID), а остальные — данные.
        //т.е. в каждой порции ответа содержится requestId, чтобы на сервере собрать всё до кучи правильно.
        public static void sendBinaryMessage(Session session, String requestId, byte[] data) {
            synchronized (session) { // Синхронизация на уровне сессии. Это гарантирует, что все операции, связанные с одной сессией, выполняются последовательно.
                try {

                    int length = data.length;
                    int offset = 0;
                    boolean isLast = false;
                    int chunkSize;
                    byte[] chunkData;
                    int bufferSize;

                    while (offset < length || length == 0) {
                        chunkSize = Math.min(UtilsLayer.BUFFER_SIZE, length - offset);
                        chunkData = new byte[chunkSize];

                        System.arraycopy(data, offset, chunkData, 0, chunkSize);
                        isLast = (offset + chunkSize >= length);
                        if (length == 0) isLast = true;

                        // Вычисляем размер буфера (4 байта для длины requestId, длина самого requestId, плюс данные)
                        bufferSize = Integer.BYTES + requestId.length() + chunkSize;
                        ByteBuffer chunk = ByteBuffer.allocate(bufferSize);

                        // Формируем полный пакет с метаданными
                        //ByteBuffer chunk = ByteBuffer.allocate(requestId.length() + chunkSize); // requestId length + данные
                        chunk.putInt(requestId.length()); // Длина requestId
                        chunk.put(requestId.getBytes(StandardCharsets.UTF_8)); // Сам requestId
                        chunk.put(chunkData); // Данные
                        chunk.flip();
                        // Отправляем текущий фрагмент
                        try {
                            session.getBasicRemote().sendBinary(chunk, isLast);
                        } catch (IOException e) {
                            UtilsLayer.logClient("Ошибка при отправке бинарного сообщения для запроса [" + requestId + "]: " + e.getMessage(), true);
                            throw e; // Повторно выбрасываем исключение, чтобы прервать выполнение
                        }
                        utils.UtilsLayer.logClient("Отправка части для запроса [" + requestId + "]: " + chunkSize + " байт", true);

                        if (isLast) break;
                        offset += chunkSize;
                    }

                    UtilsLayer.logClient("Бинарное сообщение для запроса [" + requestId + "] отправлено полностью", true);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }

        public int getStatusCode() {
            return statusCode;
        }

        public Map<String, String> getHeaders() {
            return headers;
        }

        public Object getBody() {
            return body;
        }


        // Если URL найден, извлекаем из него относительный путь
        public String getPartUrl(String fullUrl) {

            String relativePath = "";
            if (fullUrl != null) {
                try {
                    URL url = new URL(fullUrl);
                    relativePath = url.getPath(); // Получаем только путь без домена

                    // Добавляем query параметры, если они есть
                    if (url.getQuery() != null && !url.getQuery().isEmpty()) {
                        relativePath += "?" + url.getQuery();
                    }
                } catch (MalformedURLException e) {
                    // Обработка ошибки
                    System.err.println("Неверный формат URL: " + e.getMessage());
                }
            }
            return relativePath;
        }
private final StringBuilder requestHeaderBuild(){
    StringBuilder responseBuilder = new StringBuilder();

    // Извлекаем относительный путь из заголовка X-Request-URL


    String fullUrl = null;
//
//    // Ищем заголовок X-Request-URL в наших заголовках
//    for (Map.Entry<String, String> header : getHeaders().entrySet()) {
//        if (header.getKey().equals("X-Request-URL: ")) {
//            fullUrl = header.getValue();
//            break;
//        }
//    }

//    String relativePath = getPartUrl(fullUrl);
    String snull = getValFromResponseHead("snull");
//    // Формируем строку HTTP-статуса с относительным путем
//    responseBuilder.append("HTTP/1.1 ")
////            .append(relativePath)
//            .append(" ")
//            .append(getStatusCode())
//            .append(" OK\r\n");
    responseBuilder.append(snull+" \r\n");

    // Добавляем все заголовки, кроме X-Request-URL (его уже использовали)
    for (Map.Entry<String, String> header : getHeaders().entrySet()) {
//        if (!header.getKey().equals("X-Request-URL: ")) {
            responseBuilder.append(header.getKey())
                    .append(": ")
                    .append(header.getValue())
                    .append("\r\n");
//        }
    }


    responseBuilder.append("\r\n");
    return responseBuilder;
}

private String getValFromResponseHead(String key) {
    // Ищем заголовок X-Request-URL в наших заголовках
    for (Map.Entry<String, String> header : getHeaders().entrySet()) {
        if (header.getKey().equals(key)) {
            return header.getValue();
        }
    }
    return "";
}

protected void sendResponseToProxy(Session session, String requestId) {
            try {
//                StringBuilder responseBuilder = new StringBuilder();
//                responseBuilder.append("HTTP/1.1 ").append(getStatusCode()).append(" OK\r\n");
//                for (Map.Entry<String, String> header : getHeaders().entrySet()) {
//                    responseBuilder.append(header.getKey()).append(": ").append(header.getValue()).append("\r\n");
//                }
//                responseBuilder.append("\r\n");

                //!!!!! изменяем заголовки
                StringBuilder responseBuilder = requestHeaderBuild();

// если локальный сервер поддерживает сжатие, то он уже сжал нужные данные
//!!!!!   вот здесь нужно принимать решение сжимать ли(по размеру контента) текстовые данные для прокси или нет.
// если сам локальный сервер без сжатия работает. то мы можем проверить необходимость сжатия и сжать в этом случае

                //отправляем не сжатый контент только если локальный сервер не сжал его хотя и поддерживает методы сжатия. т.е.контент слишком мал для этого
                //!!! проверить всегда ли в заголовках будет добавлено что контент может быть сжат, т.е.  Accept-Encoding во избежание ошибки в этом месте
//                if (isTextResponse(getHeaders().get("Content-Type")) && !HttpUtils.isCompressContent(getHeaders(),requestId) && HttpUtils.isCompressAccept(getHeaders(),requestId)) {
                if (isTextResponse(getHeaders().get("Content-Type")) && !HttpUtils.isCompressContent(getHeaders(),requestId) ) {
//            if (httpResponse.isTextResponse(httpResponse.getHeaders().get("Content-Type")) && !httpResponse.isGzipped(httpResponse.getHeaders())) {
                    String body = (String) getBody();
                    responseBuilder.append(body);
                    sendTextMessage(session, requestId, responseBuilder.toString());
                }
                //!!! тут добавить логику если локальный сервер не может сжимать данные то мы должны сами за него сжать их если это необходимо
                else {
                    //двойная отправка по очереди сообщений на прокси
                    //отправляем текстом заголовки, а затем сжатые или бинарные данные. связь по requestId на стороне сервера
                    sendTextMessage(session, requestId, responseBuilder.toString());
                    byte[] data = (byte[]) getBody();
                    //отправляем данные для этих заголовков
                    sendBinaryMessage(session, requestId, data);
                }
            } catch (Exception e) {
                UtilsLayer.logClient("Ошибка при отправке ответа для requestId [" + requestId + "]: " + e.getMessage());
                e.printStackTrace();
            } finally {
                //после отправки освобождаем место в памяти от отправленных запросов

                // !!! но этот поток создаётся только для POST запросов при приёме больших данных например
                UsersSessionManager usersSessionManager=UsersSessionManager.getInstance();
//                usersSessionManager.
                usersSessionManager.removeRequestFromSession(requestId);
            }
        }

        /**
         * Модифицирует пути в HTML, CSS и JS контенте, добавляя префикс "/p/{deviceid}/" к ссылкам.
         */
        protected String modifyHtmlPaths(String content, String contentType) {
            // Определяем, какой тип контента обрабатываем
            boolean isHtml = contentType.startsWith("text/html");
            boolean isCss = contentType.startsWith("text/css");
            boolean isJs = contentType.contains("javascript");


            // Регулярные выражения для поиска путей
//        String htmlRegex = "(href|src|background-image)\\s*=\\s*[\"']([^\"']+)[\"']";
            String htmlRegex = "(href|src|background-image|action)\\s*=\\s*[\"']([^\"']+)[\"']";
            String cssRegex = "url\\(\\s*['\"]?([^'\")]+)['\"]?\\s*\\)";
            String jsRegex = "['\"](/[^'\"]+)['\"]";
            String jsVarRegex = "(const|let|var)\\s+([a-zA-Z_][a-zA-Z0-9_]*)\\s*=\\s*[\"'](/[^\"']+)[\"'];";

            // Если тип контента не поддерживается, возвращаем контент без изменений
            if (!isHtml && !isCss && !isJs) {
                UtilsLayer.logClient("неизвестный тип контента");
                return content;
            }

            // Если это HTML, обрабатываем его как HTML, CSS и JS
            if (isHtml) {
                content = applyRegex(content, htmlRegex, "html");
                content = applyRegex(content, cssRegex, "css");
                content = applyRegex(content, jsVarRegex, "js-var");
//            content = applyRegex(content, jsRegex, "js");
            } else if (isCss) {
                // Если это CSS, обрабатываем только CSS
                content = applyRegex(content, cssRegex, "css");
            } else if (isJs) {
                // Если это JS, обрабатываем только JS
                content = applyRegex(content, jsRegex, "js");
            }

            return content;
        }

        private String applyRegex(String content, String regex, String type) {
            Pattern pattern = Pattern.compile(regex);
            Matcher matcher = pattern.matcher(content);

            StringBuffer modifiedContent = new StringBuffer();

            while (matcher.find()) {
                String path;
                if ("html".equals(type)) {
                    // Для HTML извлекаем путь из атрибутов href, src, background-image и action
                    path = matcher.group(2);
                } else if ("js-var".equals(type)) {
                    // Для JS-переменных извлекаем путь из группы 3
                    path = matcher.group(3);
                } else {
                    // Для CSS и JS извлекаем путь из группы 1
                    path = matcher.group(1);
                }

                // Если путь начинается с "/" и не является абсолютным URL
                if (path.startsWith("/") && !path.startsWith("http://") && !path.startsWith("https://") && !path.startsWith("//")) {
                    // Добавляем префикс
                    String newPath = "/p/" + UtilsLayer.MY_CONFIG.getDEVICEID() + path;

                    // Заменяем старое значение на новое
                    if ("html".equals(type)) {
                        matcher.appendReplacement(modifiedContent, matcher.group(1) + "=\"" + newPath + "\"");
                    } else if ("css".equals(type)) {
                        matcher.appendReplacement(modifiedContent, "url('" + newPath + "')");
                    } else if ("js".equals(type)) {
                        matcher.appendReplacement(modifiedContent, "'" + newPath + "'");
                    } else if ("js-var".equals(type)) {
                        matcher.appendReplacement(modifiedContent, matcher.group(1) + " " + matcher.group(2) + " = \"" + newPath + "\";");
                    }
                } else {
                    // Оставляем путь без изменений
                    matcher.appendReplacement(modifiedContent, matcher.group(0));
                }
            }

            // Добавляем оставшуюся часть строки
            matcher.appendTail(modifiedContent);

            return modifiedContent.toString();
        }


    }


//}
