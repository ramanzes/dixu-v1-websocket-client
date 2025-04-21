package services;
import org.json.JSONObject;
import repository.UserSession;
import repository.UsersSessionManager;
import utils.HttpUtils;
import utils.UtilsLayer;
import websocket.WebSocketInputStream;

import javax.websocket.Session;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class BusinessLogicLayer {

    private HttpResponse httpResponse;
    private UsersSessionManager usersSessionManager = UsersSessionManager.getInstance();

    // Единый пул потоков для всех задач очистки ресурсов
    private final ScheduledExecutorService scheduledExecutor = Executors.newScheduledThreadPool(2);

    // Множество для отслеживания обрабатываемых запросов
    private final Set<String> activeRequests = Collections.synchronizedSet(new HashSet<>());

    //с прокси сервера все запросы приходят сюда
    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server. SessionID ["+session.getId().toString()+"]");
    }

    //с прокси сервера все запросы приходят сюда
    public void onClose(Session session) {
        UtilsLayer.logClient("Not Connected to server. SessionID ["+session.getId().toString()+"]");
        // Правильное завершение пула потоков при закрытии сессии
        scheduledExecutorShutdown();
    }

    // Метод для корректного завершения пула потоков
    private void scheduledExecutorShutdown() {
        if (!scheduledExecutor.isShutdown()) {
            scheduledExecutor.shutdown();
            try {
                if (!scheduledExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                    scheduledExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduledExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    //получаем все поля заголовка только без первой строки с методом( GET/POST ) и url который мы исправим при вызове
    public static String parseHeadersToJson(String input) {
        JSONObject json = new JSONObject();
        String[] lines = input.split("\\r?\\n");

        for (int i = 1; i < lines.length; i++) { // Пропускаем первую строку
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            int colonIndex = line.indexOf(':');
            if (colonIndex == -1) continue; // Пропускаем строки без двоеточия

            String key = line.substring(0, colonIndex).trim();
            String value = "";
            if (key.toLowerCase().startsWith("host")) {
                value = "localhost:"+ UtilsLayer.MY_CONFIG.getLOCALWEBPORT();
            } else {
                value = line.substring(colonIndex + 1).trim();
            }

            json.put(key, value);
        }

        StringBuilder headers = new StringBuilder();
        for (String key : json.keySet()) {
            headers.append(key)
                    .append(": ")
                    .append(json.getString(key))
                    .append("\r\n");
        }
        String updateHeaders = headers.toString();
        return updateHeaders;
    }

    //сюда попадаем когда поступают бинарные данные, по идее только в том случае если с прокси приходят POST данные
    //на прокси реализуем что все данные POST будут бинарные. т.к. текстовые будем сжимать
    public void onBinaryMessage(byte[] data, Session session, boolean last) throws IOException {
        // Read the first byte to determine if the data is compressed  // собственный флаг сжатия устанавливаемый на прокси
        boolean isGzip = data[0] == 1;
        UtilsLayer.logClient("флаг сжатия = "+isGzip);

        // Size of device ID + forward slash + 36-character UUID
        int requestIdLength = UtilsLayer.MY_CONFIG.getDEVICEID().length() + 1 + 36;

        // Extract the requestId, skipping the first byte (compression flag), so offset is 1
        //сервер сжимает данные не всего сообщения, а только тела. не трогая флаг сжатия и idзапроса
        String requestId = new String(data, 1, requestIdLength, StandardCharsets.UTF_8);

        // Проверка, активен ли запрос или уже завершён
        if (!activeRequests.contains(requestId)) {
            UtilsLayer.logClient("Получены данные для завершенного requestId [" + requestId + "], игнорируем", true);
            return;
        }

        // Extract the data
        byte[] chunkData = Arrays.copyOfRange(data, 1 + requestIdLength, data.length);

        UserSession userSession = usersSessionManager.getUserSessionByRequestId(requestId);
        if (userSession == null) {
            UtilsLayer.logClient("Сессия не найдена для requestId [" + requestId + "], игнорируем данные", true);
            return;
        }

        if (isGzip) {
            UtilsLayer.logClient("получено байт данных до распаковки "+String.valueOf(chunkData.length), true);
            //если локальный сервер не поддерживает сжатие, распаковываем
            if (userSession.getLocServWithCompress()) {
                chunkData = utils.UtilsLayer.decompressGzip(chunkData);
            }
            UtilsLayer.logByteToString(chunkData);
        }

        UtilsLayer.logClient("We are receiving binary POST data with this requestId=" + requestId);

        // Получаем поток, но не создаём новый, если его нет
        WebSocketInputStream inputStream = getExistingInputStream(requestId);
        if (inputStream != null) {
            synchronized (inputStream) {
                inputStream.addData(chunkData);
                UtilsLayer.logClient("Added " + chunkData.length + " bytes to the stream for requestId [" + requestId + "]", true);

                // If last chunk, mark the stream as complete
                if (last) {
                    // Mark that all data has been received, but don't close the stream yet
                    inputStream.markAllDataReceived();
                    UtilsLayer.logClient("All binary data received for requestId [" + requestId + "]", true);
                }
            }
        } else {
            UtilsLayer.logClient("Stream for requestId [" + requestId + "] not found, likely already processed", true);
        }
    }

    // Метод для получения существующего потока без создания нового
    private WebSocketInputStream getExistingInputStream(String requestId) {
        String sessionId = usersSessionManager.getSessionIdByRequestId(requestId);
        if (sessionId == null) {
            return null;
        }

        try {
            // Используем другой метод для получения существующего потока без создания нового
            ConcurrentHashMap<String, WebSocketInputStream> sessionStreams =
                    usersSessionManager.getStreamMapForSession(sessionId);

            if (sessionStreams != null) {
                return sessionStreams.get(requestId);
            }
        } catch (Exception e) {
            UtilsLayer.logClient("Ошибка при получении потока для requestId [" + requestId + "]: " + e.getMessage());
        }
        return null;
    }

    // Метод для завершения потока с защитой от повторного вызова
    public void finishStream(String requestId) {
        if (!activeRequests.remove(requestId)) {
            // Запрос уже был обработан, выходим
            return;
        }

        WebSocketInputStream inputStream = getExistingInputStream(requestId);
        if (inputStream != null) {
            synchronized (inputStream) {
                inputStream.signalProcessingComplete();
                inputStream.close(); // Сигнализируем о завершении потока
                usersSessionManager.removeRequestFromSession(requestId);
                UtilsLayer.logClient("Завершён поток для requestId [" + requestId + "]", true);
            }
        } else {
            // Просто логируем, не бросаем исключение
            UtilsLayer.logClient("Поток для requestId [" + requestId + "] не найден при завершении, возможно уже завершён", true);
        }
    }

    // Событие при получении сообщения с прокси-сервера по сокету
    //обычные запросы http проксируются сюда с прокси таким образом
    public void onMessage(String message, Session session) throws IOException {
        UtilsLayer.logClient("Received message: " + message, true);

        // Идём внутрь условия, если это отправляемый с прокси request
        if (message.startsWith("GET") || message.startsWith("POST")) {
            // Извлекаем requestId из заголовков
            String requestId = HttpRequest.extractRequestId(message);

            // Проверка на дубликат сообщения
            if (activeRequests.contains(requestId)) {
                UtilsLayer.logClient("Обнаружен дубликат requestId [" + requestId + "], игнорируем", true);
                return;
            }

            // Отмечаем запрос как активный
            activeRequests.add(requestId);

            String clientSessionId = HttpRequest.extractClientSessionId(message);
            UtilsLayer.logClient("requestId = " + requestId, true);

            //так, как первое, что мы получаем это всего текстовые данные, т.е. заголовки запросов, то здесь производим заполнение данных по пользователю этим устройством
            //проследить за освобождением ресурса после отправки ответа(и бинарного по этому же idзапроса)
            usersSessionManager.addRequestToSession(clientSessionId, requestId);

            // Извлекаем метод (GET или POST)
            String method = message.split(" ")[0];
            UtilsLayer.logClient("method = " + method, true);

            // Извлекаем путь и query parameters
            String resourcePath = message.split(" ")[1];
            if (resourcePath.isEmpty()) {
                resourcePath = "/"; // Путь по умолчанию
            }
            final String finalResourcePath = resourcePath; // Создаем новую переменную final
            UtilsLayer.logClient("resourcePath = " + resourcePath, true);

            // Формируем URL для локального сервера
            String localServerUrl = UtilsLayer.MY_CONFIG.getLOCALHOSTURL() + resourcePath;
            UtilsLayer.logClient("localServerUrl = " + localServerUrl, true);

            // получаем из сообщения от прокси заголовки, чтобы проксировать их на локальный сервер
            String updateHeaders = parseHeadersToJson(message);

            String requestWithCookies = method + " " + resourcePath + " HTTP/1.1\r\n"
                    + updateHeaders
                    + "\r\n"; // Пустая строка в конце заголовков
            UtilsLayer.logClient("requestWithCookies:" + requestWithCookies, true);

            // Флаг для отслеживания завершения запроса
            final AtomicBoolean requestProcessed = new AtomicBoolean(false);

            // Создаём таймаут для запроса на случай зависания
            ScheduledFuture<?> timeoutTask = scheduleTimeoutTask(requestId, requestProcessed);

            try {
                // Получаем данные с локального сервера через потоки если это POST может быть и большой
                if (message.startsWith("POST")) {
                    // Создаём поток для POST-запроса
                    WebSocketInputStream inputStream = usersSessionManager.createOrGetInputStream(requestId);
                    UtilsLayer.logClient(inputStream.toString());

                    // Asynchronously send the request to the internal server
                    CompletableFuture.runAsync(() -> {
                        try {
                            httpResponse = fetchResourceFromLocalServer(finalResourcePath, method, requestWithCookies, requestId, inputStream);
                            if (httpResponse != null) {
                                httpResponse.sendResponseToProxy(session, requestId);
                            }
                        } catch (Exception e) {
                            UtilsLayer.logClient("Error processing POST request for requestId [" + requestId + "]: " + e.getMessage());
                            e.printStackTrace();

                            // Отправляем ошибку клиенту
                            try {
                                Map<String, String> errorHeaders = new HashMap<>();
                                errorHeaders.put("Content-Type", "text/plain; charset=utf-8");
                                HttpResponse errorResponse = new HttpResponse(500, errorHeaders,
                                        "Внутренняя ошибка сервера: " + e.getMessage());
                                errorResponse.sendResponseToProxy(session, requestId);
                            } catch (Exception ex) {
                                UtilsLayer.logClient("Не удалось отправить сообщение об ошибке: " + ex.getMessage());
                            }
                        } finally {
                            // Отмечаем запрос как обработанный
                            requestProcessed.set(true);

                            // Отменяем таймаут
                            timeoutTask.cancel(false);

                            // Schedule cleanup after a small delay to ensure no more access
                            scheduledExecutor.schedule(() -> {
                                finishStream(requestId);
                            }, 500, TimeUnit.MILLISECONDS);
                        }
                    });

                } else {
                    // Для GET-запросов проксируем заголовки / тело ответа в объекте httpResponse
                    try {
                        httpResponse = fetchResourceFromLocalServer(resourcePath, method, requestWithCookies, requestId);
                        if (httpResponse != null) {
                            httpResponse.sendResponseToProxy(session, requestId);
                        }
                    } catch (Exception e) {
                        UtilsLayer.logClient("Error processing GET request for requestId [" + requestId + "]: " + e.getMessage());
                        e.printStackTrace();

                        // Отправляем ошибку клиенту
                        Map<String, String> errorHeaders = new HashMap<>();
                        errorHeaders.put("Content-Type", "text/plain; charset=utf-8");
                        HttpResponse errorResponse = new HttpResponse(500, errorHeaders,
                                "Внутренняя ошибка сервера: " + e.getMessage());
                        errorResponse.sendResponseToProxy(session, requestId);
                    } finally {
                        // Отмечаем запрос как обработанный
                        requestProcessed.set(true);

                        // Отменяем таймаут
                        timeoutTask.cancel(false);

                        // Для GET запросов сразу освобождаем ресурсы
                        finishStream(requestId);
                    }
                }
            } catch (Exception e) {
                // Обработка исключений на верхнем уровне
                UtilsLayer.logClient("Критическая ошибка в обработке запроса [" + requestId + "]: " + e.getMessage());
                e.printStackTrace();

                // Отмечаем запрос как обработанный
                requestProcessed.set(true);

                // Отменяем таймаут
                timeoutTask.cancel(false);

                // Освобождаем ресурсы
                finishStream(requestId);
            }
        }
    }

    // Планирование задачи отслеживания таймаута
    private ScheduledFuture<?> scheduleTimeoutTask(String requestId, AtomicBoolean requestProcessed) {
        return scheduledExecutor.schedule(() -> {
            if (!requestProcessed.get()) {
                UtilsLayer.logClient("Timeout for requestId [" + requestId + "], cleaning up resources", true);
                finishStream(requestId);
            }
        }, 30, TimeUnit.SECONDS); // 30 секунд таймаут
    }

    // для POST запросов
    protected HttpResponse fetchResourceFromLocalServer(String resourcePath, String method,
                                                        String requestWithCookies, String requestId, WebSocketInputStream inputStream) {
        HttpURLConnection connection = null;
        try {
            //создаём соединение с локальным сервером
            connection = createLocalWebConnection(resourcePath, method, requestWithCookies, requestId);

            // Отключаем автоматический редирект
            connection.setInstanceFollowRedirects(false);  // <-- Ключевая настройка!

            // Потоковая передача данных
            try (OutputStream os = connection.getOutputStream()) {
                byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
                int bytesRead = 0;
                while ((bytesRead = inputStream.myread(buffer)) != -1) {
                    os.write(buffer, 0, bytesRead);

                    // Логирование содержимого буфера (только актуальные данные)
                    UtilsLayer.logClient("Read " + bytesRead + " bytes from the stream");
                    byte[] actualData = Arrays.copyOf(buffer, bytesRead); // Копируем только прочитанные байты
                    UtilsLayer.logClient("Buffer content: ", true);
                    UtilsLayer.logByteToString(actualData);

                    os.flush(); // Обеспечиваем немедленную отправку
                    Arrays.fill(buffer, (byte) 0); // Очистка буфера
                }
            }

            // Получаем ответ
            int statusCode = connection.getResponseCode();

            // Извлекаем requestUrl из соединения
            String requestUrl = connection.getURL().toString(); // Получаем полный URL с query параметрами

            // Получаем заголовки ответа
            Map<String, String> responseHeaders = new HashMap<>();
            for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
                if (entry.getKey() != null)
                    responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
                else
                    responseHeaders.put("snull", String.join("; ", entry.getValue()));
                if (HttpRequest.isHtmlPure(resourcePath))
                    UtilsLayer.logClient("responseHeaders=[" + entry.getKey() + "]:{" + entry.getValue() + "}", true);
            }

            // Добавляем новый заголовок с requestUrl
            responseHeaders.put("X-Request-URL", requestUrl);

            // Ключевое изменение: используем правильный поток в зависимости от статуса ответа
            InputStream responseStream;
            if (statusCode >= 400) {
                // Для ошибочных статусов используем getErrorStream()
                responseStream = connection.getErrorStream();
                // Если поток ошибки пустой, создаем пустой поток
                if (responseStream == null) {
                    responseStream = new ByteArrayInputStream(new byte[0]);
                }
            } else {
                // Для успешных статусов используем getInputStream()
                responseStream = connection.getInputStream();
            }

            String contentType = responseHeaders.get("Content-Type");

            try {
                if (contentType != null && HttpResponse.isTextResponse(contentType) && !HttpUtils.isCompressContent(responseHeaders, requestId)) {
                    StringBuilder bodyBuilder = new StringBuilder();
                    try (BufferedReader in = new BufferedReader(new InputStreamReader(responseStream))) {
                        String inputLine;
                        while ((inputLine = in.readLine()) != null) {
                            bodyBuilder.append(inputLine).append("\n");
                        }
                    }
                    return new HttpResponse(statusCode, responseHeaders, bodyBuilder.toString());
                } else {
                    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                    try {
                        byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
                        int bytesRead;
                        while ((bytesRead = responseStream.read(buffer)) != -1) {
                            outputStream.write(buffer, 0, bytesRead);
                        }
                    } finally {
                        responseStream.close();
                    }
                    return new HttpResponse(statusCode, responseHeaders, outputStream.toByteArray());
                }
            } finally {
                if (responseStream != null && responseStream != connection.getInputStream() && responseStream != connection.getErrorStream()) {
                    responseStream.close(); // Закрываем поток, если он был создан нами
                }
            }
        } catch (Exception e) {
            UtilsLayer.logClient("Ошибка при отправке POST-запроса для requestId [" + requestId + "]: " + e.getMessage());
            e.printStackTrace();

            // Создаем базовый ответ с ошибкой вместо возврата null
            Map<String, String> errorHeaders = new HashMap<>();
            errorHeaders.put("Content-Type", "text/plain; charset=utf-8");
            return new HttpResponse(500, errorHeaders, "Внутренняя ошибка сервера при POST-запросе: " + e.getMessage());
        } finally {
            // Закрываем соединение
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    // Фильтруем заголовки если не поддерживает сжатие локальный сервер
    protected String[] updateHeadersGzip(String requestWithCookies, String requestId) {
        Set<String> headersToRemove = new HashSet<>(Arrays.asList("accept-encoding", "Another-Header"));
        String[] headers = requestWithCookies.split("\r\n");

        UserSession userSession = usersSessionManager.getUserSessionByRequestId(requestId);
        if (userSession == null) {
            return headers; // Безопасно возвращаем исходные заголовки, если сессия не найдена
        }

        //только если были установлены изменения, только после первой проверки параметров локального сервера на этом поприще
        boolean flag = false;
        if (!userSession.getLocServWithCompress() && flag) {
            return Arrays.stream(headers)
                    .filter(header -> !headersToRemove.contains(header.split(":")[0].trim()))
                    .toArray(String[]::new);
        } else {
            return headers;
        }
    }

    //устанавливаем заголовки соединения согласно данным
    protected HttpURLConnection createLocalWebConnection(String resourcePath, String method, String requestWithCookies, String requestId) throws IOException {
        URL url = new URL(UtilsLayer.MY_CONFIG.getLOCALHOSTURL()+resourcePath);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod(method);

        // Устанавливаем doOutput в true для POST-запросов
        if ("POST".equalsIgnoreCase(method)) {
            connection.setDoOutput(true); // Разрешаем запись данных
        }

        // Устанавливаем в connection заголовки(от прокси) полученные с параметрами при вызове этого метода
        String[] headers = updateHeadersGzip(requestWithCookies, requestId);

        for (String header : headers) {
            if (header.contains(":")) {
                String[] keyValue = header.split(":", 2);
                connection.setRequestProperty(keyValue[0].trim(), keyValue[1].trim());
                UtilsLayer.logClient("Установлен заголовок: " + keyValue[0].trim() + " = " + keyValue[1].trim(), true);
            }
        }

        // Настройка таймаутов соединения
        connection.setConnectTimeout(15000); // 15 секунд
        connection.setReadTimeout(30000);    // 30 секунд

        return connection;
    }

    //Для GET запросов
    protected HttpResponse fetchResourceFromLocalServer(String resourcePath, String method, String requestWithCookies, String requestId) {
        HttpURLConnection connection = null;
        try {
            //создаём соединение с локальным сервером
            connection = createLocalWebConnection(resourcePath, method, requestWithCookies, requestId);
            // Отключаем автоматический редирект
            connection.setInstanceFollowRedirects(false);  // <-- Ключевая настройка!

            // Получаем статус-код
            int statusCode = connection.getResponseCode();
            String response = connection.getResponseMessage();

            // Получаем заголовки ответа
            Map<String, String> responseHeaders = new HashMap<>();
            for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
                if (entry.getKey() != null)
                    responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
                else
                    responseHeaders.put("snull", String.join("; ", entry.getValue()));
                if (HttpRequest.isHtmlPure(resourcePath))
                    UtilsLayer.logClient("responseHeaders=[" + entry.getKey() + "]:{" + entry.getValue() + "}", true);
            }

            // Ключевое изменение: используем правильный поток в зависимости от статуса ответа
            InputStream inputStream;
            if (statusCode >= 405) {
                // Для ошибочных статусов используем getErrorStream()
                inputStream = connection.getErrorStream();
                // Если поток ошибки пустой, создаем пустой поток
                if (inputStream == null) {
                    inputStream = new ByteArrayInputStream(new byte[0]);
                }
            } else {
                // Для успешных статусов используем getInputStream()
                inputStream = connection.getInputStream();
            }

            String contentType = responseHeaders.get("Content-Type");

            // Обрабатываем ответ в зависимости от типа контента
            if (contentType != null && (HttpResponse.isTextResponse(contentType)) && !HttpUtils.isCompressContent(responseHeaders, requestId)) {
                // Текстовые данные (HTML, CSS, JS)
                StringBuilder bodyBuilder = new StringBuilder();
                try (BufferedReader in = new BufferedReader(new InputStreamReader(inputStream))) {
                    String inputLine;
                    while ((inputLine = in.readLine()) != null) {
                        bodyBuilder.append(inputLine).append("\n");
                    }
                }
                return new HttpResponse(statusCode, responseHeaders, bodyBuilder.toString());
            } else {
                // Бинарные данные (сжатые данные, или изображения. Или не html,css, а шрифты и т.д.)
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                try {
                    byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
                    int bytesRead;
                    while ((bytesRead = inputStream.read(buffer)) != -1) {
                        outputStream.write(buffer, 0, bytesRead);
                    }
                } finally {
                    inputStream.close();
                }
                return new HttpResponse(statusCode, responseHeaders, outputStream.toByteArray());
            }
        } catch (Exception e) {
            UtilsLayer.logClient("Ошибка при отправке " + method + "-запроса для requestId [" + requestId + "]: " + e.getMessage());
            e.printStackTrace();

            // Создаем базовый ответ с ошибкой вместо возврата null
            Map<String, String> errorHeaders = new HashMap<>();
            errorHeaders.put("Content-Type", "text/plain; charset=utf-8");
            return new HttpResponse(500, errorHeaders, "Внутренняя ошибка сервера: " + e.getMessage());
        } finally {
            // Закрываем соединение
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}