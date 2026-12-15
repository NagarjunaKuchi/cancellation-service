package ug.go.nira.cancellation.e2e.support;

/** All environment-specific values come from environment variables or system properties. No secrets in code. */
public final class Config {
    private Config() {}

    public static String get(String name, String def) {
        String v = System.getenv(name);
        if (v == null || v.isBlank()) v = System.getProperty(name);
        return (v == null || v.isBlank()) ? def : v;
    }

    public static String require(String name) {
        String v = get(name, null);
        if (v == null) throw new IllegalStateException("Environment variable " + name + " is required (see e2e/README.md)");
        return v;
    }

    public static final String BASE_URL  = get("E2E_BASE_URL", "http://localhost:4200/api/v1");
    public static final String ROOT_URL  = get("E2E_ROOT_URL", "http://localhost:4200");
    public static final String SERVICE_URL = get("E2E_SERVICE_URL", "http://localhost:18080");
    public static final String TOKEN_URL = get("E2E_TOKEN_URL", "http://localhost:8081/realms/nira/protocol/openid-connect/token");
    public static final String CLIENT_ID = get("E2E_CLIENT_ID", "cancellation-e2e");
    public static final String DB_URL    = get("E2E_DB_URL", "jdbc:postgresql://127.0.0.1:5433/cancellation");
    public static final String DB_USER   = get("E2E_DB_USER", "cancellation");
    public static final String COMPOSE_DIR = get("E2E_COMPOSE_DIR", "");   // only for fault-injection tests
    public static String userPassword() { return require("E2E_USER_PASSWORD"); }
    public static String dbPassword()   { return require("E2E_DB_PASSWORD"); }
}
