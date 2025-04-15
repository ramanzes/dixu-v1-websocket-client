package utils;

import repository.ThisDevice;
import repository.UserSession;
import repository.UsersSessionManager;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class HttpUtils {

    // Метод для извлечения deviceId из строки
    public static String extractDeviceId(String requestId) {
        // Разделяем строку по символу '|'
        String[] parts = requestId.split("\\|");
        // Возвращаем первый элемент, который является deviceId
        return parts.length > 0 ? parts[0] : null;
    }


    public static boolean isGzipSupported(String serverUrl) {
        try {
            URL url = new URL(serverUrl);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");

            // Устанавливаем заголовок Accept-Encoding: gzip
            connection.setRequestProperty("Accept-Encoding", "gzip");

            // Отправляем запрос
            connection.connect();

            // Проверяем заголовок Content-Encoding в ответе
            String contentEncoding = connection.getHeaderField("Content-Encoding");
            if (contentEncoding != null && (
                    contentEncoding.toLowerCase().contains("gzip") ||
                            contentEncoding.toLowerCase().contains("zstd") ||
                            contentEncoding.toLowerCase().contains("br") ||
                            contentEncoding.toLowerCase().contains("deflate")
            )) {
                return true; // Сервер вернул сжатый ответ
            }

            // Дополнительно можно проверить, поддерживает ли сервер сжатие, даже если он не сжал ответ
            String acceptEncoding = connection.getHeaderField("Accept-Encoding");
            if (acceptEncoding != null && (
                    acceptEncoding.toLowerCase().contains("gzip")||
                            acceptEncoding.toLowerCase().contains("zstd")||
                            acceptEncoding.toLowerCase().contains("br")||
                            acceptEncoding.toLowerCase().contains("deflate")
            ))
            {
                return true; // Сервер поддерживает gzip, но не сжал ответ (например, данные слишком маленькие)
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
        return false; // Сервер не поддерживает gzip или произошла ошибка
    }


    public static Set<String> getAllPossibleMethods(){
        // Определяем поддерживаемые методы сжатия
        Set<String> allSupportedMethods = new HashSet<>();
        allSupportedMethods.add("gzip");
        allSupportedMethods.add("deflate");
        allSupportedMethods.add("br");
        allSupportedMethods.add("compress");
        allSupportedMethods.add("zstd");
        return allSupportedMethods;
    }
    public static Map<String,String> getLowerCaseHeaders(Map<String, String> headers){
        // Создаем новую карту с ключами в нижнем регистре
        Map<String, String> lowerCaseHeaders = new HashMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            lowerCaseHeaders.put(entry.getKey().toLowerCase(), entry.getValue());
        }
        return lowerCaseHeaders;
    }



    public static boolean isCompressAccept(Map<String, String> responseHeaders,String requestId){
        return isCompressed(responseHeaders,requestId)[1];
    }
    public static boolean isCompressContent(Map<String, String> responseHeaders,String requestId){
       return isCompressed(responseHeaders,requestId)[0];
    }

    //изначально этот заголовки в этом методе подставляются из ответа от локального сервера на проксируемые заголовки запроса
    //это метод выявляет сжат ли контент согласно заголовкам Content-Encoding в первом элементе массива
    //и поддерживает ли сжатие Accept-Encoding во втором элементе массива
    private static boolean[] isCompressed(Map<String, String> responseHeaders,String requestId) {

        boolean[] result = new boolean[2]; // results[0] для content-encoding, results[1] для accept-encoding
       //инициация
        result[0]=false;
        result[1]=result[0];

        // Проверка значений по ключу "Content-Encoding" и "Accept-Encoding"
//        responseHeaders.forEach((key, value) -> {
//           UtilsLayer.logClient(key+"  "+value);
//        });
        UsersSessionManager usersSessionManager = UsersSessionManager.getInstance();
        UserSession userSession = usersSessionManager.getUserSessionByRequestId(requestId);


//        ThisDevice device = ThisDevice.getInstance();
        responseHeaders.forEach((key, value) -> {
            //сжат ли контент
            if (key.toLowerCase().contains("content-encoding")) {
                result[0] = getAllPossibleMethods().stream()
                        .anyMatch(encoding -> value.toLowerCase().contains(encoding));
            }

            userSession.setLocServWithCompress(result[0]);

            if (!userSession.getLocServWithCompress()){
                //поддерживается ли вообще сжатие для методов этого пользовательского браузера
                if (key.toLowerCase().contains("accept-encoding")) {
                    result[1] = getAllPossibleMethods().stream()
                            .anyMatch(encoding -> value.toLowerCase().contains(encoding));
                }
                userSession.setUserMethodCompress(getSupportedCompressionMethods(responseHeaders,"accept-encoding"));
                //присваиваем устройству !?В ЭТОЙ СЕССИИ!? возможные методы
//              ThisDevice.getInstance().setMethodCompress(getSupportedCompressionMethods(responseHeaders,"accept-encoding"));
            }
        });
        return result;
//        создать мапу для всех запросов где у каждого будет информация по этому параметру
    }


    // Метод, возвращающий множество поддерживаемых методов сжатия, найденных в заголовке
    public static Set<String> getSupportedCompressionMethods(Map<String, String> headers, String key) {
        Set<String> supportedMethods = new HashSet<>();

        // Получаем значение заголовка key например Content-Encoding, приводя ключ к нижнему регистру content-encoding
        String encoding = getLowerCaseHeaders(headers).get(key.toLowerCase());

        if (encoding != null) {
            encoding = encoding.toLowerCase();

            // Проверяем, какие из поддерживаемых методов присутствуют в заголовке
            for (String method : getAllPossibleMethods()) {
                if (encoding.contains(method)) {
                    supportedMethods.add(method);
                }
            }
        }

        return supportedMethods;
    }

}
