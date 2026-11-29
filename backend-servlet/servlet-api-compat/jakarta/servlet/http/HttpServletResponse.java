package jakarta.servlet.http;

import java.io.IOException;
import java.io.PrintWriter;

public interface HttpServletResponse {
    int SC_OK = 200;
    int SC_CREATED = 201;
    int SC_BAD_REQUEST = 400;
    int SC_UNAUTHORIZED = 401;
    int SC_FORBIDDEN = 403;
    int SC_NOT_FOUND = 404;
    int SC_METHOD_NOT_ALLOWED = 405;
    int SC_CONFLICT = 409;
    int SC_INTERNAL_SERVER_ERROR = 500;

    void setStatus(int sc);
    void setContentType(String type);
    void setCharacterEncoding(String charset);
    void setHeader(String name, String value);
    default void addHeader(String name, String value) { setHeader(name, value); }
    PrintWriter getWriter() throws IOException;
}
