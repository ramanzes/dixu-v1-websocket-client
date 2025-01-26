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
