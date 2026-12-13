import java.nio.file.*;
import java.sql.*;
import java.util.*;

/**
 * 通过 JDBC 执行 SQL 脚本（无 psql 环境使用）。
 * 连接信息来自环境变量 DB_URL / DB_USERNAME / DB_PASSWORD，不落盘。
 * 用法：java -cp postgresql.jar script/local/SqlRunner.java [--query "SQL"] [--stop] file1.sql file2.sql ...
 * 每个文件作为一条多语句请求（简单查询协议）整体执行；出错时整个文件由服务端回滚（除非脚本自带 COMMIT）。
 */
public class SqlRunner {
    public static void main(String[] args) throws Exception {
        String url = System.getenv("DB_URL"), user = System.getenv("DB_USERNAME"), pwd = System.getenv("DB_PASSWORD");
        if (url == null || user == null || pwd == null) {
            System.err.println("需要 DB_URL / DB_USERNAME / DB_PASSWORD 环境变量");
            System.exit(2);
        }
        boolean stop = false;
        String query = null;
        List<String> files = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--stop")) stop = true;
            else if (args[i].equals("--query")) query = args[++i];
            else if (args[i].equals("--list")) {
                for (String l : Files.readAllLines(Path.of(args[++i]))) {
                    if (!l.isBlank() && !l.startsWith("#")) files.add(l.trim());
                }
            }
            else files.add(args[i]);
        }
        int failed = 0;
        if (query != null) {
            try (Connection c = DriverManager.getConnection(url, user, pwd); Statement s = c.createStatement()) {
                boolean rs = s.execute(query);
                while (true) {
                    if (rs) {
                        try (ResultSet r = s.getResultSet()) {
                            ResultSetMetaData m = r.getMetaData();
                            while (r.next()) {
                                StringBuilder b = new StringBuilder();
                                for (int i = 1; i <= m.getColumnCount(); i++) b.append(i > 1 ? " | " : "").append(r.getString(i));
                                System.out.println(b);
                            }
                        }
                    } else if (s.getUpdateCount() == -1) break;
                    rs = s.getMoreResults();
                }
            }
        }
        for (String f : files) {
            String sql = Files.readString(Path.of(f));
            // 每个文件独立连接：脚本里带 BEGIN 且中途失败时不会污染后续文件
            try (Connection c = DriverManager.getConnection(url, user, pwd); Statement s = c.createStatement()) {
                try {
                    s.execute(sql);
                    System.out.println("OK     " + f);
                } catch (SQLException e) {
                    failed++;
                    System.out.println("FAILED " + f + " :: " + e.getMessage().replace('\n', ' '));
                    if (stop) break;
                }
            }
        }
        System.exit(failed == 0 ? 0 : 1);
    }
}
