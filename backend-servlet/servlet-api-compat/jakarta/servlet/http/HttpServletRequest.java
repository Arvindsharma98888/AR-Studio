package jakarta.servlet.http;

import java.io.BufferedReader;
import java.io.IOException;

public interface HttpServletRequest {
    String getMethod();
    String getRequestURI();
    String getParameter(String name);
    BufferedReader getReader() throws IOException;
}
