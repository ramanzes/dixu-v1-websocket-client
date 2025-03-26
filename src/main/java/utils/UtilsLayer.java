package utils;

import config.MyConfig;
import websocket.WebSocketLayer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class UtilsLayer {

    //важный объект класса конфигураций, использующий константы во всём приложении из файла config.config.properties
    public final static MyConfig MY_CONFIG = MyConfig.getMyConfig();
    //при отправке текстовых в json возникает ошибка если буфер будет 8192. а для бинарных ошибка на стороне сервера. поэтому 4096
    public static final int BUFFER_SIZE = 4096;

    public static String getTimeNow(){
        // Получаем текущее время в человеческом формате
        LocalDateTime now = LocalDateTime.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        String formattedTime = now.format(formatter);
        // Вычисляем время выполнения
        long duration = System.nanoTime(); // Время в наносекундах
        double durationInMillis = duration / 1_000_000.0; // Преобразуем в миллисекунды
        return formattedTime+"("+durationInMillis+"ms)";
    };

    //для логов в продакшн всегда будут независимо от состояния константы DEBUG
    public static void logClient(String logs) {
           System.out.print("websocket-client Logs(" + getTimeNow() + "): dev=[" + MY_CONFIG.getDEVICEID() + "]:");
           StackTraceElement[] stackTrace = Thread.currentThread().getStackTrace();
           StackTraceElement caller = stackTrace[2]; // 0 - это getStackTrace, 1 - logClient, 2 - вызывающий метод
           String className = caller.getClassName();
           String methodName = caller.getMethodName();
           System.out.println("[" + className + "." + methodName + "] " + logs);
    }



    public static void logByteToString(byte[] data) throws UnsupportedEncodingException {
        logClient("--------------------S-------------------------------",true);
        // Преобразуем байты в строку
        String decodedString = new String(data, StandardCharsets.UTF_8);
        //Метод возвращает строку, которая содержит только валидные данные для декодирования. т.к. мы нарезаем данные частями. то для логирования обрезка малой части невалидных данных не принципиальна
        String cleanedString = extractValidUrlEncodedData(decodedString);
        String result = URLDecoder.decode(cleanedString, "UTF-8");
        logClient(result,true);
        logClient("--------------------E-------------------------------",true);
    }

    public static void logDecodeUnGzip(byte[] data) throws IOException {
        // Распаковываем данные
        byte[] decompressedData = decompressGzip(data);
        logByteToString(decompressedData);
    }

    //упаковка в gZip
    public static byte[] compressGzip(byte[] data) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        try (GZIPOutputStream gzipOutputStream = new GZIPOutputStream(byteArrayOutputStream)) {
            gzipOutputStream.write(data);
        }
        return byteArrayOutputStream.toByteArray();
    }

// распаковка gZip данных
    public static byte[] decompressGzip(byte[] compressedData) throws IOException {
        try (ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(compressedData);
             GZIPInputStream gzipInputStream = new GZIPInputStream(byteArrayInputStream);
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int len;
            while ((len = gzipInputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, len);
            }
            return outputStream.toByteArray();
        }
    }






    /**
     * ИСКЛЮЧИТЕЛЬНО ДЛЯ ЛОГИРОВАНИЯ Т.К. ОБРЕЗАЕТ ДАННЫЕ ИЗ-ЗА ТОГО ЧТО ЧАНКИ НЕВОЗМОЖНО КОНТРОЛИРОВАТЬ НА ЭТОМ ПОПРЩИЕ
     * Возвращает строку с валидными URL-encoded последовательностями.
     * Удаляет все неполные или некорректные последовательности.
     *
     * @param input Исходная строка
     * @return Строка с валидными данными для декодирования
     */
    public static String extractValidUrlEncodedData(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }

        // Регулярное выражение для поиска валидных %XX последовательностей
        Pattern pattern = Pattern.compile("((?:%[0-9A-Fa-f]{2})+)|([^%]+)");
        Matcher matcher = pattern.matcher(input);

        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            // Если найдена валидная %XX последовательность или обычный текст
            if (matcher.group(1) != null || matcher.group(2) != null) {
                result.append(matcher.group());
            }
        }

        return result.toString();
    }




    //логи для дебага
    //неважно что ставит пользователь true или false так как если он указывает этот параметр, то будет действовать условие из константы. благодаря перезагрузки метода
    public static void logClient(String logs, boolean debug) {
        if (UtilsLayer.MY_CONFIG.DEBUG) {
            System.out.println("----------------Start--------------------------------------------------------------------------------------------------------------");
            System.out.print("websocket-client Logs(" + getTimeNow() + "): dev=[" + MY_CONFIG.getDEVICEID() + "]:");
            StackTraceElement[] stackTrace = Thread.currentThread().getStackTrace();
            StackTraceElement caller = stackTrace[2]; // 0 - это getStackTrace, 1 - logClient, 2 - вызывающий метод
            String className = caller.getClassName();
            String methodName = caller.getMethodName();
            System.out.println("[" + className + "." + methodName + "] " + logs);
            System.out.println("*****************End**************************************************************************************************************");
        }
    }

    public static void logClientLine(){
        logClient("__________________________________________________________________________________________________________________________________________________________________________________________");
    }


}