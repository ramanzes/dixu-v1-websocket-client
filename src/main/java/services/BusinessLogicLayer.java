package services;
//import com.google.gson.JsonObject;
//import netscape.javascript.JSObject;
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

public class BusinessLogicLayer {

    private HttpResponse httpResponse;
//    private HttpRequest httpRequest=new HttpRequest();
    private UsersSessionManager usersSessionManager = UsersSessionManager.getInstance();


//
//    // Хранилище потоков для каждого requestId
//    private final Map<String, WebSocketInputStream> inputStreamMap = new ConcurrentHashMap<>();

    //с прокси сервера все запросы приходят сюда
    public void onOpen(Session session) {
        UtilsLayer.logClient("Connected to server. SessionID ["+session.getId().toString()+"]");
    }

    //с прокси сервера все запросы приходят сюда
    public void onClose(Session session) {
        UtilsLayer.logClient("Not Connected to server. SessionID ["+session.getId().toString()+"]");
    }



    //получаем все поля заголовка только без первой строки с методом( GET/POST ) и url который мы исправим при вызове
    public static String parseHeadersToJson(String input) {
        JSONObject json = new JSONObject();
        String[] lines = input.split("\\r?\\n");

        for (int i = 1; i < lines.length; i++) { // Пропускаем первую строку
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
//            utils.UtilsLayer.logClient(i+" line = "+line,true);
            int colonIndex = line.indexOf(':');
            if (colonIndex == -1) continue; // Пропускаем строки без двоеточия



            String key = line.substring(0, colonIndex).trim();
            String value = "";// line.substring(colonIndex + 1).trim();
            if (key.toLowerCase().startsWith("host")) {
                value = "localhost:"+ UtilsLayer.MY_CONFIG.getLOCALWEBPORT();
            } else {
                value = line.substring(colonIndex + 1).trim();
            }

            json.put(key, value);
        }

//        json.remove("X-Request-Id"); // Удаляем чтобы не дублировалось !!! закоментил т.к. это можно делать не здесь а здесь updateHeadersGzip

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
        // Extract the data
        byte[] chunkData = Arrays.copyOfRange(data, 1 + requestIdLength, data.length);

//        String sessionId = sessionManager.getSessionIdByRequestId(requestId);
        UserSession userSession = usersSessionManager.getUserSessionByRequestId(requestId);

        //здесь код метода когда мы сжимаем вручную на прокси, формируя свои пакеты в сокете, по своему протоколу, где первые флаги это флаг сжатия и idзапроса
        //!!! это будет лишним если между пользователем и прокси будет настроено сжатие по стандартному протоколу.
        // однако выбранные методы сжатия должны поддерживаться локальным сервером на устройстве
        // If the data is compressed, decompress it
        // эта механика нужна для первого подключения, когда мы не знаем об устройстве, т.е. когда выбранные методы сжатия между прокси и пользовательским браузером ещё не выбраны.
        // когда они будут выбраны нам нужно их передать сюда на устройство для этой сессии пользователя
        // после этого нам в первом ответе для пользователя от прокси, нужно вернуть информацию о поддерживаемых методах для этой sessionID и на прокси, после чего обмен будет идти по стандартному протоколу

// !!! вот тут не понял, зачем !last в условии. что последний не распаковываем?
//        if (isGzip && !last) {

            if (isGzip ) {
            UtilsLayer.logClient("получено байт данных до распаковки "+String.valueOf(chunkData.length), true);
            //если локальный сервер не поддерживает сжатие, распаковываем
//            if (!HttpUtils.MY_CONFIG.isLocalhostSupportGzip())
            if (userSession.getLocServWithCompress())
//                    !HttpUtils.getDevice().getLocalservWithCompress())
            //эту информацию будем брать из мапы по requestId которую мы создадим с помощью HttpUtils.isCompressed()
            {
                chunkData = utils.UtilsLayer.decompressGzip(chunkData);
            }

            UtilsLayer.logByteToString(chunkData);
        }
        UtilsLayer.logClient("We are receiving binary POST data with this requestId=" + requestId);
//        websocket.WebSocketInputStream inputStream = inputStreamMap.get(requestId);

        WebSocketInputStream inputStream = usersSessionManager.createOrGetInputStream(requestId);
        if (inputStream != null && !inputStream.isClosed()) {
            inputStream.addData(chunkData);
            UtilsLayer.logClient("Added " + chunkData.length + " bytes to the stream for requestId [" + requestId + "]", true);
            // Instead of finishing the stream here, just mark it as complete
            // The actual finish() will be called after processing
            if (last) {
                // Mark that all data has been received, but don't close the stream yet
                inputStream.markAllDataReceived();
                UtilsLayer.logClient("All binary data received for requestId [" + requestId + "]", true);
            }

        } else {
            UtilsLayer.logClient("Stream for requestId [" + requestId + "] not found", true);
        }
    }



    // Метод для завершения потока
    public void finishStream(String requestId) {

        WebSocketInputStream inputStream =  usersSessionManager.createOrGetInputStream(requestId);

        if (inputStream != null) {
            inputStream.signalProcessingComplete();
            inputStream.close(); // Сигнализируем о завершении потока
            usersSessionManager.removeRequestFromSession(requestId);
//            inputStreamMap.remove(requestId); // Удаляем поток из хранилища
            UtilsLayer.logClient("Завершён поток для requestId [" + requestId + "]", true);
        } else throw new RuntimeException("Поток для requestId [" + requestId + "] не был найден для завершения");
    }



//    // Метод для получения InputStream по requestId
//    public WebSocketInputStream createOrGetInputStream(String requestId) {
//        WebSocketInputStream inputStream = inputStreamMap.get(requestId);
//        if (inputStream==null) {
//            inputStream = new WebSocketInputStream();
//            inputStreamMap.put(requestId, inputStream);
//        } //else throw new RuntimeException("поток с таким запросом уже был создан ранее "+requestId);
//        return inputStream;
//    }
//


// Событие при получении сообщения с прокси-сервера по сокету
    //обычные запросы http проксируются сюда с прокси таким образом
    public void onMessage(String message, Session session) throws IOException {
        UtilsLayer.logClient("Received message: " + message, true);

        // Идём внутрь условия, если это отправляемый с прокси request
        if (message.startsWith("GET") || message.startsWith("POST")) {
            // Извлекаем requestId из заголовков
            String requestId = HttpRequest.extractRequestId(message);

            String clientSessionId = HttpRequest.extractClientSessionId(message);
            UtilsLayer.logClient("requestId = " + requestId, true);


           //так, как первое, что мы получаем это всего текстовые данные, т.е. заголовки запросов, то здесь производим заполнение данных по пользователю этим устройством
           //проследить за освобождением ресурса после отправки ответа(и бинарного по этому же idзапроса)
            usersSessionManager.addRequestToSession(clientSessionId,requestId);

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
            //в заголовках мы убрали поле requestId// но sessionId пока не трогали !!!! проверить зачем убрали

            String requestWithCookies = method + " " + resourcePath + " HTTP/1.1\r\n"
                    + updateHeaders
                    + "\r\n"; // Пустая строка в конце заголовков
            UtilsLayer.logClient("requestWithCookies:" + requestWithCookies, true);

            // Получаем данные с локального сервера через потоки если это POST может быть и большой
            if (message.startsWith("POST"))
            {
                // Создаём поток для POST-запроса //т.к. текстовое сообщение с заголовком по идее должно прийти первым...
                //requestId у них одинаковые// в потоке же мы получаем бинарные данные созданный в onBinaryMessage
                WebSocketInputStream inputStream = usersSessionManager.createOrGetInputStream(requestId);
                UtilsLayer.logClient(inputStream.toString());



                // Asynchronously send the request to the internal server
                new Thread(() -> {
                    try {
// resourcePath не может быть изменена внутри лямбда-выражения, если она не объявлена как final или "эффективно финальная".
                        //метод в реальном времени передаёт поток на локальный сервер, поступающих из тела post данных, проксируемых от клиента через серверную часть приложения
                        httpResponse = fetchResourceFromLocalServer(finalResourcePath, method, requestWithCookies, requestId, inputStream);
                        if (httpResponse != null) {
                           httpResponse.sendResponseToProxy(session, requestId);
                        }
                    } catch (Exception e) {
                        UtilsLayer.logClient("Error processing POST request for requestId [" + requestId + "]: " + e.getMessage());
                        e.printStackTrace();
                    } finally {
                        // Signal that processing is complete
//                        inputStream.signalProcessingComplete();

                        // Schedule cleanup after a small delay to ensure no more access
                        ScheduledExecutorService executor = Executors.newScheduledThreadPool(1);
                        executor.schedule(() -> {
//                            inputStream.close();
//                            inputStreamMap.remove(requestId);
                            finishStream(requestId);
                            UtilsLayer.logClient("Cleaned up stream for requestId [" + requestId + "]", true);
                            executor.shutdown();
                        }, 2000, TimeUnit.MILLISECONDS);
                    }
                }).start();

            }
            //либо если GET никаких потоков там быть не может в запросе
            else {
                // Для GET-запросов проксируем заголовки / тело ответа в объекте httpResponse
                httpResponse  = fetchResourceFromLocalServer(resourcePath, method, requestWithCookies, requestId);
                if (httpResponse != null) {
                    httpResponse.sendResponseToProxy(session, requestId);
                }
            }


        }
    }

    // для POST запросов
    protected HttpResponse fetchResourceFromLocalServer(String resourcePath, String method, String requestWithCookies, String requestId, WebSocketInputStream inputStream) {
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

            //!!! вот здесь не понял какой ещё поток для ответа после отправки пост запроса?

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


//// для POST запросов
//protected HttpResponse fetchResourceFromLocalServer(String resourcePath, String method, String requestWithCookies, String requestId, WebSocketInputStream inputStream) {
//    try {
//        //создаём соединение с локальным сервером
//        HttpURLConnection connection = createLocalWebConnection(resourcePath,method,requestWithCookies,requestId);
//
//        // Отключаем автоматический редирект
//        connection.setInstanceFollowRedirects(false);  // <-- Ключевая настройка!
//        // Потоковая передача данных
//        try (OutputStream os = connection.getOutputStream()) {
//            byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
//            int bytesRead=0;
//            while ((bytesRead = inputStream.myread(buffer)) != -1) {
//                os.write(buffer, 0, bytesRead);
//
//                // Логирование содержимого буфера (только актуальные данные)
//                UtilsLayer.logClient("Read " + bytesRead + " bytes from the stream");
//                byte[] actualData = Arrays.copyOf(buffer, bytesRead); // Копируем только прочитанные байты
//                UtilsLayer.logClient("Buffer content: ", true);
//                UtilsLayer.logByteToString(actualData);
//
//                os.flush(); // Обеспечиваем немедленную отправку
//                Arrays.fill(buffer, (byte) 0); // Очистка буфера
//            }
//        }
//
//        // Получаем ответ
//        int statusCode = connection.getResponseCode();
//
//        // Извлекаем requestUrl из соединения
//        String requestUrl = connection.getURL().toString(); // Получаем полный URL с query параметрами
//
//        Map<String, String> responseHeaders = new HashMap<>();
////        for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
////            if (entry.getKey() != null) {
////                responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
////            }
////        }
////
//
//        for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
//            if (entry.getKey() != null)
//                responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
//            else
//                responseHeaders.put("snull", String.join("; ", entry.getValue()));
//            if (HttpRequest.isHtmlPure(resourcePath))
//                UtilsLayer.logClient("responseHeaders=[" + entry.getKey() + "]:{" + entry.getValue() + "}", true);
//        }
//
//
//
//
//
//        // Добавляем новый заголовок с requestUrl
//        responseHeaders.put("X-Request-URL: ",requestUrl);
//
//        //  ВОТ ЗДЕСЬ ПОДУМАТЬ НА СЧЁТ СЖАТИЯ РАСЖАТИЯ. НЕ ПОЛУЧИТСЯ ЛИ НАХЛЁСТ. Т.К. ТЕЛО POST У МЕНЯ СЖИМАЕТСЯ ПО СОБСТВЕННОЙ ЛОГИКЕ НА ПРОКСИ
//        //обычно пост данные отправляются уже после получения первого ответа, т.е. только после понимания о методах сжатия...
//
//        if (HttpResponse.isTextResponse(responseHeaders.get("Content-Type")) && !HttpUtils.isCompressContent(responseHeaders,requestId)) {
////        if (HttpResponse.isTextResponse(responseHeaders.get("Content-Type")) && !HttpResponse.isGzipped(responseHeaders)) {
//            StringBuilder bodyBuilder = new StringBuilder();
//            try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
//                String inputLine;
//                while ((inputLine = in.readLine()) != null) {
//                    bodyBuilder.append(inputLine).append("\n");
//                }
//            }
//            return new HttpResponse(statusCode, responseHeaders, bodyBuilder.toString());
//        } else {
//            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//            try (InputStream responseStream = connection.getInputStream()) {
//                byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
//                int bytesRead;
//                while ((bytesRead = responseStream.read(buffer)) != -1) {
//                    outputStream.write(buffer, 0, bytesRead);
//                }
//            }
//            //возвращаем от локального сервера из потока уже собранное целиком тело ответа
//            //!!! какое ещё тело ответа ???? здесь в потоке мы отправляем данные через пост. тело ответа это просто результат этой операции
//            return new HttpResponse(statusCode, responseHeaders, outputStream.toByteArray());
//        }
//    } catch (Exception e) {
//        UtilsLayer.logClient("Ошибка при отправке POST-запроса для requestId [" + requestId + "]: " + e.getMessage());
//        e.printStackTrace();
//        return null;
//    }
//}


    // Фильтруем заголовки если не поддерживает сжатие локальный сервер
    protected String[] updateHeadersGzip(String requestWithCookies, String requestId) {
        Set<String> headersToRemove = new HashSet<>(Arrays.asList("accept-encoding", "Another-Header"));
        String[] headers = requestWithCookies.split("\r\n");

//        if (!UtilsLayer.MY_CONFIG.isLocalhostSupportGzip()) {
       UserSession userSession = usersSessionManager.getUserSessionByRequestId(requestId);


        //только если были установлены изменения, только после первой проверки параметров локального сервера на этом поприще
        // !!!! внимание когда следует сбросить этот флаг.!!!!!!!!!!!!!!!!!! разобраться
        // зачем я вообще удаляю этот заголовок, локальный сервер САМ УДАЛИТ если не поддерживает при ответе!!!!!!!!!!!
//        boolean flag = userSession.isItIsHasChange();
        boolean flag = false;
            if (!userSession.getLocServWithCompress() && flag) {
//        if (!HttpUtils.getDevice().getLocalservWithCompress()) {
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
            if (statusCode >= 400) {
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



//    //Для GET запросов
//    protected HttpResponse fetchResourceFromLocalServer(String resourcePath, String method, String requestWithCookies, String requestId) {
//        try {
//
//            //создаём соединение с локальным сервером
//            HttpURLConnection connection = createLocalWebConnection(resourcePath,method,requestWithCookies,requestId);
//
//            // Отключаем автоматический редирект
//            connection.setInstanceFollowRedirects(false);  // <-- Ключевая настройка!
//
//            // Получаем статус-код
//            int statusCode = connection.getResponseCode();
//            String response = connection.getResponseMessage();
////            connection.getHeaderField(0);
//
//            // Получаем заголовки ответа
//            Map<String, String> responseHeaders = new HashMap<>();
//
//
//            for (Map.Entry<String, List<String>> entry : connection.getHeaderFields().entrySet()) {
////                if (entry.getKey() != null) {
//                    if (entry.getKey() != null)
//                        responseHeaders.put(entry.getKey(), String.join("; ", entry.getValue()));
//                    else
//                        responseHeaders.put("snull", String.join("; ", entry.getValue()));
//                    if (HttpRequest.isHtmlPure(resourcePath))
//                        UtilsLayer.logClient("responseHeaders=[" + entry.getKey() + "]:{" + entry.getValue() + "}", true);
////                } else entry.set
//            }
//
//
////??? куда здесь деваются поля кук и других заголовков после ответа
//            String contentType = responseHeaders.get("Content-Type");
//            // Обрабатываем ответ в зависимости от типа контента
//
//            if (contentType != null && (HttpResponse.isTextResponse(contentType)) && !HttpUtils.isCompressContent(responseHeaders,requestId)) {
////            if (contentType != null && (HttpResponse.isTextResponse(contentType)) && !HttpResponse.isGzipped(responseHeaders)) {
////            if (contentType != null && (contentType.startsWith("text/") || contentType.contains("javascript") || contentType.contains("css"))) {
//                // Текстовые данные (HTML, CSS, JS)
//                StringBuilder bodyBuilder = new StringBuilder();
//                try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
//                    String inputLine;
//                    while ((inputLine = in.readLine()) != null) {
//                        bodyBuilder.append(inputLine).append("\n");
//                    }
//                }
//
//// !!!     в общем здесь нужно принудительно сжимать данные по протоколу сжатия установленному между клиентом и прокси
//// GZIP, раз локальный сервер не поддерживает сжатие
//// или лучше будет в этом случае на серверной стороне(это видно и здесь из запросов) сразу определять какие методы сжатия допустимы на запрашивающего пользователя и работать
////по этому методу сжатия если gzip например у него не поддерживается, а поддерживается другой. во всех остальных случаях gzip
//
//
////!!! при этом из этого метода нужно сделать только один return сжатых данных
//                return new HttpResponse(statusCode, responseHeaders, bodyBuilder.toString());
//            } else {
//                // Бинарные данные (сжатые данные, или изображения. Или не html,css, а шрифты и т.д.)
//                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
//                try (InputStream inputStream = connection.getInputStream()) {
//                    byte[] buffer = new byte[UtilsLayer.BUFFER_SIZE];
//                    int bytesRead;
//                    while ((bytesRead = inputStream.read(buffer)) != -1) {
//                        outputStream.write(buffer, 0, bytesRead);
//                    }
//                }
//
//// !!!! вот здесь получается лишняя задержка т.е. мы сначала получаем данные с локального сервера на клиента полностью. а только затем проксируем дальше
//
//                //возвращаем от локального сервера из потока уже собранное целиком тело ответа
//                return new HttpResponse(statusCode, responseHeaders, outputStream.toByteArray());
//            }
//        } catch (Exception e) {
//            UtilsLayer.logClient("Ошибка при отправке GET-запроса для requestId [" + requestId + "]: " + e.getMessage());
//            e.printStackTrace();
//            return null;
//        }
//    }



}