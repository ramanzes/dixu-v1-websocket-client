package config;

import repository.ThisDevice;
import utils.HttpUtils;
import utils.exceptions.MyOtherExceptions;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Properties;

public class MyConfig {
    private String DEVICEID, IPWS, PORTWS, LOCALWEBPORT, LOCALWEBPORTSSL, LOCALHOSTURL, LOCALHOMEURL, AUTH_TOKEN;
//    private boolean localhostSupportGzip;
    public boolean DEBUG = false;

    private static MyConfig myConfig;

    public String getDEVICEID() {
        return DEVICEID;
    }

    public String getIPWS() {
        return IPWS;
    }

    public String getPORTWS() {
        return PORTWS;
    }

    public String getLOCALWEBPORT() {
        return LOCALWEBPORT;
    }

    public String getLOCALWEBPORTSSL() {
        return LOCALWEBPORTSSL;
    }

    public String getLOCALHOMEURL() {
        return LOCALHOMEURL;
    }

    public String getLOCALHOSTURL() {
        if (this.getLOCALHOMEURL().isEmpty()) return "http://" + LOCALHOSTURL + ":" + getLOCALWEBPORT();
        else return "http://" + LOCALHOSTURL + ":" + getLOCALWEBPORT()+"/"+getLOCALHOMEURL();
    }

    // New getters and setters for authentication token
    public String getAUTH_TOKEN() {
        return AUTH_TOKEN;
    }

    public String getLOCALHOSTURLSSL() {
        return "https://" + LOCALHOSTURL + ":" + getLOCALWEBPORTSSL();
    }

//    public boolean isLocalhostSupportGzip() {
//        return this.localhostSupportGzip;
//    }


    // Статический метод для получения экземпляра класса
    public static MyConfig getMyConfig() {
        if (myConfig == null) {
            myConfig = new MyConfig();
        }
        return myConfig;
    }

//приватный конструктор патерн синглтон
    private MyConfig() {
        Properties properties = new Properties();
        try (InputStream input = MyConfig.class.getClassLoader().getResourceAsStream("config.properties")) {
            if (input == null) {
                throw new MyOtherExceptions("не заполнен файл конфигураций \"main.resources.config.properties\"");
            }
            properties.load(input);

            this.DEVICEID = properties.getProperty("DEVICEID");
            this.IPWS = properties.getProperty("IPWS");
            this.PORTWS = properties.getProperty("PORTWS");

            this.LOCALWEBPORT = properties.getProperty("LOCALWEBPORT");
            this.LOCALWEBPORTSSL = properties.getProperty("LOCALWEBPORTSSL");
            this.LOCALHOSTURL = properties.getProperty("LOCALHOSTURL");
            this.LOCALHOMEURL = properties.getProperty("LOCALHOMEURL");

            this.AUTH_TOKEN = properties.getProperty("AUTH_TOKEN");

           //мне нужно понимание поддерживает ли локальный сервер сжатие по методам конкретного пользователя и его браузера. т.е. мне нужно это делать для каждого запроса. а не так
//            this.localhostSupportGzip = HttpUtils.isGzipSupported(getLOCALHOSTURL());
            this.DEBUG= Boolean.parseBoolean(properties.getProperty("DEBUG"));

//            System.out.println("Application Name: " + appName);
//            System.out.println("Application Version: " + appVersion);
        } catch (IOException ex) {
            ex.printStackTrace();
        }


    }




}
