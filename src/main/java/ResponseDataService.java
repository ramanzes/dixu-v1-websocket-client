import java.util.HashMap;
import java.util.Map;

public class ResponseDataService {
    private final HashMap<String,String> responseHeaders = new HashMap<>();

    public void addRespHeaders(String cookie){
        this.responseHeaders.put("Set-Cookie",cookie);
    }

}
