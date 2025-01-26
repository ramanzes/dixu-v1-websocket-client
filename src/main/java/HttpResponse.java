import com.google.gson.JsonObject;

import javax.websocket.Session;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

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
        private final String body;

        public HttpResponse(int statusCode, Map<String, String> headers, String body) {
            this.statusCode = statusCode;
            this.headers = headers;
            this.body = body;
        }

        public static void sendTextMessage(Session session, String requestId, String message) {
            try {
    //            logClient("Отправка текстового сообщения для запроса [" + requestId + "]");

                int length = message.length();
                int offset = 0;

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
                    UtilsLayer.logClient("Отправка части для запроса [" + requestId + "]: " + chunkSize + " символов",true);

                    offset += chunkSize;
                }

                UtilsLayer.logClient("Текстовое сообщение для запроса [" + requestId + "] отправлено полностью",true);
            } catch (Exception e) {
                UtilsLayer.logClient("Ошибка при отправке текстового сообщения для запроса [" + requestId + "]: " + e.getMessage());
                e.printStackTrace();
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

        //Добавьте requestId в начало данных. первые байты содержат requestId (UUID), а остальные — данные
        public static void sendBinaryMessage(Session session, String requestId, byte[] data) {
            try {
                // Вычисление хэша отправляемых данных
                String dataHash = calculateHash(data);
    //            logClient("Получены данные для запроса [" + requestId + "]: " + Base64.getEncoder().encodeToString(data));
                UtilsLayer.logClient("Хэш данных для бинарного запроса [" + requestId + "]: " + dataHash,true);

                int length = data.length;
                int offset = 0;

                while (offset < length) {
                    int chunkSize = Math.min(UtilsLayer.BUFFER_SIZE, length - offset);
                    byte[] chunkData = new byte[chunkSize];

                    System.arraycopy(data, offset, chunkData, 0, chunkSize);
                    boolean isLast = (offset + chunkSize >= length);

                    // Вычисляем размер буфера (4 байта для длины requestId, длина самого requestId, плюс данные)
                    int bufferSize = Integer.BYTES + requestId.length() + chunkSize;
                    ByteBuffer chunk = ByteBuffer.allocate(bufferSize);

                    // Формируем полный пакет с метаданными
                    //ByteBuffer chunk = ByteBuffer.allocate(requestId.length() + chunkSize); // requestId length + данные
                    chunk.putInt(requestId.length()); // Длина requestId
                    chunk.put(requestId.getBytes(StandardCharsets.UTF_8)); // Сам requestId
                    chunk.put(chunkData); // Данные
                    chunk.flip();
                    // Отправляем текущий фрагмент
                    session.getBasicRemote().sendBinary(chunk, isLast);
                    UtilsLayer.logClient("Отправка части для запроса [" + requestId + "]: " + chunkSize + " байт",true);

                    offset += chunkSize;
                }

                UtilsLayer.logClient("Бинарное сообщение для запроса [" + requestId + "] отправлено полностью",true);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        public int getStatusCode() {
            return statusCode;
        }

        public Map<String, String> getHeaders() {
            return headers;
        }

        public String getBody() {
            return body;
        }
    }


//}
