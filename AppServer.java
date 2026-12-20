import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

public class AppServer {
    // Update DB_PASS with your MySQL root password
    private static final String DB_URL = "jdbc:mysql://localhost:3306/cognitive_load_planner";
    private static final String DB_USER = "root";
    private static final String DB_PASS = YOUR_PASSWORD;

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);

        server.createContext("/api/dashboard", AppServer::handleDashboard);
        server.createContext("/api/submit-quiz", AppServer::handleSubmitQuiz);
        server.createContext("/api/toggle-mode", AppServer::handleToggleMode);
        server.createContext("/", exchange -> {
            byte[] html = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("index.html"));
            exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, html.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(html);
            }
        });

        server.setExecutor(null);
        System.out.println("====================================================");
        System.out.println("Cognitive Load Planner Server running on port 8080");
        System.out.println("Test API: http://localhost:8080/api/dashboard");
        System.out.println("====================================================");
        server.start();
    }

    private static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
    }

    private static void sendJson(HttpExchange exchange, int statusCode, String json) throws IOException {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void handleDashboard(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 204, "");
            return;
        }
        try (Connection conn = getConnection()) {
            int studentId = 1;

            PreparedStatement psStudent = conn.prepareStatement("SELECT * FROM students WHERE student_id = ?");
            psStudent.setInt(1, studentId);
            ResultSet rsS = psStudent.executeQuery();
            rsS.next();
            String name = rsS.getString("name");
            double hMax = rsS.getDouble("h_max");
            double currentLoad = rsS.getDouble("current_load");
            String loadLevel = rsS.getString("current_load_level");
            String prevLoadLevel = rsS.getString("prev_load_level");
            String planMode = rsS.getString("plan_mode");

            PreparedStatement psTopics = conn.prepareStatement(
                    "SELECT *, DATEDIFF(exam_date, CURDATE()) AS days_left FROM topics WHERE student_id = ?");
            psTopics.setInt(1, studentId);
            ResultSet rsT = psTopics.executeQuery();

            List<Map<String, Object>> topics = new ArrayList<>();
            StringBuilder topicsJson = new StringBuilder("[");
            int minDays = 999;
            int maxErrors = 0;

            while (rsT.next()) {
                Map<String, Object> t = new HashMap<>();
                t.put("id", rsT.getInt("topic_id"));
                t.put("subject", rsT.getString("subject"));
                t.put("name", rsT.getString("topic_name"));
                t.put("d", rsT.getInt("difficulty"));
                t.put("base_hours", rsT.getDouble("base_hours"));
                t.put("m", rsT.getDouble("mastery"));
                t.put("D", rsT.getInt("days_left"));
                t.put("w", rsT.getDouble("exam_weight"));
                t.put("errors", rsT.getInt("repeated_errors"));
                topics.add(t);

                minDays = Math.min(minDays, rsT.getInt("days_left"));
                maxErrors = Math.max(maxErrors, rsT.getInt("repeated_errors"));

                if (topicsJson.length() > 1)
                    topicsJson.append(",");
                topicsJson.append(String.format(Locale.US,
                        "{\"id\":%d,\"subject\":\"%s\",\"name\":\"%s\",\"difficulty\":%d,\"mastery\":%.2f,\"daysLeft\":%d,\"errors\":%d}",
                        t.get("id"), t.get("subject"), t.get("name"), t.get("d"), t.get("m"), t.get("D"),
                        t.get("errors")));
            }
            topicsJson.append("]");

            double lastAcc = 0.75;
            PreparedStatement psLastQuiz = conn.prepareStatement(
                    "SELECT accuracy FROM quiz_sessions WHERE student_id = ? ORDER BY session_id DESC LIMIT 1");
            psLastQuiz.setInt(1, studentId);
            ResultSet rsQ = psLastQuiz.executeQuery();
            if (rsQ.next())
                lastAcc = rsQ.getDouble("accuracy");

            String firedRule = evaluateRule(minDays, maxErrors, loadLevel, prevLoadLevel, lastAcc, planMode);
            String effectiveLoad = "FIXED".equalsIgnoreCase(planMode) ? "Low" : loadLevel;
            String planJson = buildGreedyPlanJson(topics, hMax, effectiveLoad, firedRule);

            PreparedStatement psHist = conn.prepareStatement(
                    "SELECT session_num, raw_cli, smoothed_load, effort_rating FROM quiz_sessions WHERE student_id = ? ORDER BY session_num ASC");
            psHist.setInt(1, studentId);
            ResultSet rsH = psHist.executeQuery();
            StringBuilder histJson = new StringBuilder("[");
            while (rsH.next()) {
                if (histJson.length() > 1)
                    histJson.append(",");
                histJson.append(String.format(Locale.US,
                        "{\"session\":%d,\"cli\":%.3f,\"smoothed\":%.3f,\"effort\":%d}",
                        rsH.getInt("session_num"), rsH.getDouble("raw_cli"), rsH.getDouble("smoothed_load"),
                        rsH.getInt("effort_rating")));
            }
            histJson.append("]");

            String response = String.format(Locale.US,
                    "{\"student\":{\"name\":\"%s\",\"hMax\":%.1f,\"currentLoad\":%.3f,\"loadLevel\":\"%s\",\"planMode\":\"%s\"},"
                            +
                            "\"topics\":%s,\"plan\":%s,\"history\":%s}",
                    name, hMax, currentLoad, loadLevel, planMode, topicsJson, planJson, histJson);
            sendJson(exchange, 200, response);

        } catch (Exception e) {
            e.printStackTrace();
            sendJson(exchange, 500, "{\"error\":\"" + e.getMessage().replace("\"", "'") + "\"}");
        }
    }

    private static void handleSubmitQuiz(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 204, "");
            return;
        }
        try (Connection conn = getConnection()) {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> params = parseSimpleJson(body);

            int studentId = 1;
            int topicId = Integer.parseInt(params.getOrDefault("topicId", "1"));
            double accuracy = Double.parseDouble(params.getOrDefault("accuracy", "0.6"));
            double medianTimeSec = Double.parseDouble(params.getOrDefault("medianTimeSec", "45.0"));
            double avgRetries = Double.parseDouble(params.getOrDefault("avgRetries", "1.0"));
            double hintRate = Double.parseDouble(params.getOrDefault("hintRate", "0.0"));
            double durationMin = Double.parseDouble(params.getOrDefault("durationMin", "25.0"));
            int effortRating = Integer.parseInt(params.getOrDefault("effortRating", "5"));
            String nasaStr = params.getOrDefault("nasaTlx", "");
            Double nasaTlx = nasaStr.isEmpty() ? null : Double.parseDouble(nasaStr);

            PreparedStatement psS = conn.prepareStatement("SELECT * FROM students WHERE student_id = ?");
            psS.setInt(1, studentId);
            ResultSet rsS = psS.executeQuery();
            rsS.next();
            double usualMin = rsS.getDouble("usual_session_min");
            double loadBefore = rsS.getDouble("current_load");
            String prevLevel = rsS.getString("current_load_level");

            double tRef = 45.0;
            double P = clip(1.0 - accuracy);
            double T = clip((medianTimeSec / tRef) - 1.0);
            double R = clip((avgRetries - 1.0) / 2.0);
            double H = clip(hintRate);
            double F = usualMin > 0 ? clip(((durationMin / usualMin) - 1.0) / 0.5) : 0.0;

            double rawCli = 0.20 * (P + T + R + H + F);
            double smoothedLoad = (0.6 * rawCli) + (0.4 * loadBefore);
            String newLevel = smoothedLoad < 0.35 ? "Low" : (smoothedLoad <= 0.65 ? "Moderate" : "High");

            Statement stCount = conn.createStatement();
            ResultSet rsC = stCount.executeQuery("SELECT COUNT(*) FROM quiz_sessions WHERE student_id = " + studentId);
            rsC.next();
            int sessionNum = rsC.getInt(1) + 1;

            PreparedStatement psIns = conn.prepareStatement(
                    "INSERT INTO quiz_sessions (student_id, topic_id, session_num, duration_min, accuracy, " +
                            "feature_p, feature_t, feature_r, feature_h, feature_f, raw_cli, smoothed_load, load_level, effort_rating, nasa_tlx_score) "
                            +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            psIns.setInt(1, studentId);
            psIns.setInt(2, topicId);
            psIns.setInt(3, sessionNum);
            psIns.setDouble(4, durationMin);
            psIns.setDouble(5, accuracy);
            psIns.setDouble(6, P);
            psIns.setDouble(7, T);
            psIns.setDouble(8, R);
            psIns.setDouble(9, H);
            psIns.setDouble(10, F);
            psIns.setDouble(11, rawCli);
            psIns.setDouble(12, smoothedLoad);
            psIns.setString(13, newLevel);
            psIns.setInt(14, effortRating);
            if (nasaTlx == null)
                psIns.setNull(15, Types.DOUBLE);
            else
                psIns.setDouble(15, nasaTlx);
            psIns.executeUpdate();

            PreparedStatement psTop = conn
                    .prepareStatement("SELECT mastery, repeated_errors FROM topics WHERE topic_id = ?");
            psTop.setInt(1, topicId);
            ResultSet rsTop = psTop.executeQuery();
            rsTop.next();
            double mOld = rsTop.getDouble("mastery");
            int errOld = rsTop.getInt("repeated_errors");
            double mNew = clip(0.7 * mOld + 0.3 * accuracy);
            int errNew = accuracy < 0.60 ? errOld + 1 : 0;

            PreparedStatement psUpdTop = conn
                    .prepareStatement("UPDATE topics SET mastery = ?, repeated_errors = ? WHERE topic_id = ?");
            psUpdTop.setDouble(1, mNew);
            psUpdTop.setInt(2, errNew);
            psUpdTop.setInt(3, topicId);
            psUpdTop.executeUpdate();

            PreparedStatement psUpdStu = conn.prepareStatement(
                    "UPDATE students SET current_load = ?, prev_load_level = ?, current_load_level = ? WHERE student_id = ?");
            psUpdStu.setDouble(1, smoothedLoad);
            psUpdStu.setString(2, prevLevel);
            psUpdStu.setString(3, newLevel);
            psUpdStu.setInt(4, studentId);
            psUpdStu.executeUpdate();

            String resp = String.format(Locale.US,
                    "{\"status\":\"success\",\"rawCli\":%.3f,\"smoothedLoad\":%.3f,\"loadLevel\":\"%s\",\"newMastery\":%.3f}",
                    rawCli, smoothedLoad, newLevel, mNew);
            sendJson(exchange, 200, resp);

        } catch (Exception e) {
            e.printStackTrace();
            sendJson(exchange, 500, "{\"error\":\"" + e.getMessage().replace("\"", "'") + "\"}");
        }
    }

    private static void handleToggleMode(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 204, "");
            return;
        }
        try (Connection conn = getConnection()) {
            Statement st = conn.createStatement();
            st.executeUpdate(
                    "UPDATE students SET plan_mode = IF(plan_mode='ADAPTIVE', 'FIXED', 'ADAPTIVE') WHERE student_id = 1");
            sendJson(exchange, 200, "{\"status\":\"toggled\"}");
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + e.getMessage() + "\"}");
        }
    }

    private static String evaluateRule(int minDays, int maxErrors, String loadLevel, String prevLevel, double acc,
            String mode) {
        if ("FIXED".equalsIgnoreCase(mode)) {
            return "FIXED MODE: Standard unadapted 45-min blocks active (Control Condition).";
        }
        if (minDays <= 3) {
            return "R1 (Exam Urgency): Exam within 3 days -> Prioritizing weak topics and revision.";
        }
        if (maxErrors >= 3) {
            return "R2 (Repeated Errors): 3+ errors on a topic -> Adding targeted revision before new content.";
        }
        if (!loadLevel.equals(prevLevel)) {
            return "Oscillation Guard: Load level shifted (" + prevLevel + " -> " + loadLevel
                    + "). Holding plan steady until confirmed.";
        }
        if ("High".equals(loadLevel)) {
            return acc < 0.60
                    ? "R3a (High Load & Acc < 60%): Splitting topics into 25-min blocks, lowering difficulty, adding hints."
                    : "R3b (High Load & Acc >= 60%): Shortening sessions to 25-min blocks and adding breaks.";
        }
        if ("Moderate".equals(loadLevel)) {
            return "R4 (Moderate Load): Carrying on with balanced 35-min study blocks.";
        }
        if ("Low".equals(loadLevel) && acc > 0.80) {
            return "R5 (Low Load & Acc > 80%): Advancing next topic and increasing challenge.";
        }
        return "Standard Adaptive Schedule active.";
    }

    private static String buildGreedyPlanJson(List<Map<String, Object>> topics, double hMax, String loadLevel,
            String rule) {
        double f = "Low".equals(loadLevel) ? 1.00 : ("Moderate".equals(loadLevel) ? 0.85 : 0.70);
        int blockMin = "Low".equals(loadLevel) ? 45 : ("Moderate".equals(loadLevel) ? 35 : 25);

        int totalCapMin = (int) Math.round(hMax * 60.0 * f);
        int revMin = (int) Math.round(totalCapMin * 0.20);
        int studyLeft = totalCapMin - revMin;

        List<Map<String, Object>> pool = new ArrayList<>();
        for (Map<String, Object> t : topics) {
            double r = ((double) t.get("base_hours")) * (1.0 - (double) t.get("m"));
            Map<String, Object> copy = new HashMap<>(t);
            copy.put("r", r);
            pool.add(copy);
        }

        StringBuilder blocksJson = new StringBuilder("[");
        while (studyLeft >= blockMin) {
            Map<String, Object> best = null;
            double bestPrio = -1.0;

            for (Map<String, Object> t : pool) {
                double r = (double) t.get("r");
                if (r <= 0.001)
                    continue;
                int D = Math.max((int) t.get("D"), 1);
                double w = (double) t.get("w");
                double prio = (w * r) / D;
                if (prio > bestPrio
                        || (Math.abs(prio - bestPrio) < 1e-6 && best != null && r > (double) best.get("r"))) {
                    bestPrio = prio;
                    best = t;
                }
            }
            if (best == null)
                break;

            if (blocksJson.length() > 1)
                blocksJson.append(",");
            blocksJson.append(String.format(Locale.US,
                    "{\"topic\":\"%s\",\"subject\":\"%s\",\"durationMin\":%d,\"priority\":%.3f}",
                    best.get("name"), best.get("subject"), blockMin, bestPrio));

            best.put("r", Math.max(0.0, (double) best.get("r") - (blockMin / 60.0)));
            studyLeft -= blockMin;
        }
        blocksJson.append("]");

        return String.format(Locale.US,
                "{\"loadLevel\":\"%s\",\"capacityMin\":%d,\"revisionMin\":%d,\"blockSizeMin\":%d,\"firedRule\":\"%s\",\"blocks\":%s}",
                loadLevel, totalCapMin, revMin, blockMin, rule.replace("\"", "'"), blocksJson);
    }

    private static double clip(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private static Map<String, String> parseSimpleJson(String json) {
        Map<String, String> map = new HashMap<>();
        json = json.trim().replaceAll("^\\{|\\}$", "");
        if (json.isEmpty())
            return map;
        for (String pair : json.split(",")) {
            List<String> kv = Arrays.asList(pair.split(":", 2));
            if (kv.size() == 2) {
                String k = kv.get(0).trim().replaceAll("^\"|\"$", "");
                String v = kv.get(1).trim().replaceAll("^\"|\"$", "");
                map.put(k, v);
            }
        }
        return map;
    }
}
