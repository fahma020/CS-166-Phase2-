import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.sql.*;

/*
 * IMDb Explorer: Java Swing + JDBC + PostgreSQL.
 * Expected tables:
 * actor(id, fname, lname, gender)
 * movie(id, name, year)
 * directors(id, fname, lname)
 * casts(pid, mid, role)
 * movie_directors(did, mid)
 * genre(mid, genre)
 */
public class IMDbExplorer {
    // Change these settings to match your PostgreSQL database.
    private static final String URL = "jdbc:postgresql://localhost:5432/imdb";
    private static final String USER = "postgres";
    private static final String PASSWORD = "YOUR_PASSWORD";

    private Connection db;
    private JFrame frame;
    private JTable movieTable;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new IMDbExplorer().start());
    }

    private void start() {
        try {
            db = DriverManager.getConnection(URL, USER, PASSWORD);
            frame = new JFrame("IMDb Movie Explorer");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(950, 600);
            frame.setLocationRelativeTo(null);
            frame.setLayout(new BorderLayout(8, 8));

            JLabel title = new JLabel("IMDb Movie Explorer");
            title.setFont(new Font("SansSerif", Font.BOLD, 24));
            title.setBorder(BorderFactory.createEmptyBorder(12, 14, 4, 14));
            frame.add(title, BorderLayout.NORTH);

            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Movies", moviesTab());
            tabs.addTab("Actors", peopleTab(true));
            tabs.addTab("Directors", peopleTab(false));
            tabs.addTab("Genres", genresTab());
            frame.add(tabs, BorderLayout.CENTER);

            JLabel status = new JLabel("Connected to " + URL);
            status.setBorder(BorderFactory.createEmptyBorder(4, 14, 10, 14));
            frame.add(status, BorderLayout.SOUTH);

            frame.setVisible(true);
            searchMovies("");
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(null,
                "Could not connect to PostgreSQL:\n" + e.getMessage()
                + "\n\nCheck the connection settings at the top of IMDbExplorer.java.",
                "Connection error", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }

    private JPanel moviesTab() {
        JPanel p = basePanel();
        JTextField search = new JTextField();
        JButton find = new JButton("Search");
        movieTable = table();
        JButton details = new JButton("Show movie details");

        JPanel top = searchBar("Movie title:", search, find);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(details);

        find.addActionListener(e -> searchMovies(search.getText().trim()));
        search.addActionListener(e -> searchMovies(search.getText().trim()));
        details.addActionListener(e -> {
            int row = movieTable.getSelectedRow();
            if (row < 0) { message("Select a movie first."); return; }
            int modelRow = movieTable.convertRowIndexToModel(row);
            int id = Integer.parseInt(movieTable.getValueAt(modelRow, 0).toString());
            movieDetails(id);
        });

        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(movieTable), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        return p;
    }

    private JPanel peopleTab(boolean actors) {
        JPanel p = basePanel();
        JTextField search = new JTextField();
        JButton find = new JButton("Search");
        JTable results = table();
        JButton related = new JButton(actors ? "Show actor's movies" : "Show director's movies");

        Runnable runSearch = () -> {
            if (actors) {
                query(results,
                    "SELECT id, fname, lname, gender FROM actor " +
                    "WHERE LOWER(COALESCE(fname,'') || ' ' || COALESCE(lname,'')) LIKE LOWER(?) " +
                    "ORDER BY lname, fname LIMIT 200",
                    "%" + search.getText().trim() + "%", "ID", "First name", "Last name", "Gender");
            } else {
                query(results,
                    "SELECT id, fname, lname FROM directors " +
                    "WHERE LOWER(COALESCE(fname,'') || ' ' || COALESCE(lname,'')) LIKE LOWER(?) " +
                    "ORDER BY lname, fname LIMIT 200",
                    "%" + search.getText().trim() + "%", "ID", "First name", "Last name");
            }
        };

        find.addActionListener(e -> runSearch.run());
        search.addActionListener(e -> runSearch.run());
        related.addActionListener(e -> {
            int row = results.getSelectedRow();
            if (row < 0) { message("Select a person first."); return; }
            row = results.convertRowIndexToModel(row);
            int id = Integer.parseInt(results.getValueAt(row, 0).toString());
            String name = results.getValueAt(row, 1) + " " + results.getValueAt(row, 2);
            if (actors) actorMovies(id, name);
            else directorMovies(id, name);
        });

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(related);
        p.add(searchBar(actors ? "Actor name:" : "Director name:", search, find), BorderLayout.NORTH);
        p.add(new JScrollPane(results), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        runSearch.run();
        return p;
    }

    private JPanel genresTab() {
        JPanel p = basePanel();
        JTextField search = new JTextField();
        JButton find = new JButton("Search");
        JTable results = table();
        Runnable runSearch = () -> query(results,
            "SELECT DISTINCT genre FROM genre WHERE LOWER(genre) LIKE LOWER(?) ORDER BY genre LIMIT 200",
            "%" + search.getText().trim() + "%", "Genre");
        find.addActionListener(e -> runSearch.run());
        search.addActionListener(e -> runSearch.run());
        p.add(searchBar("Genre:", search, find), BorderLayout.NORTH);
        p.add(new JScrollPane(results), BorderLayout.CENTER);
        runSearch.run();
        return p;
    }

    private JPanel basePanel() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        return p;
    }

    private JPanel searchBar(String label, JTextField field, JButton button) {
        JPanel p = new JPanel(new BorderLayout(8, 0));
        p.add(new JLabel(label), BorderLayout.WEST);
        p.add(field, BorderLayout.CENTER);
        p.add(button, BorderLayout.EAST);
        return p;
    }

    private JTable table() {
        JTable t = new JTable();
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setAutoCreateRowSorter(true);
        return t;
    }

    private void setRows(JTable table, String[] columns, java.util.List<Object[]> rows) {
        table.setModel(new DefaultTableModel(rows.toArray(new Object[0][]), columns) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        });
        table.setFillsViewportHeight(true);
    }

    private void searchMovies(String term) {
        query(movieTable,
            "SELECT id, name, year FROM movie WHERE LOWER(name) LIKE LOWER(?) ORDER BY name LIMIT 200",
            "%" + term + "%", "ID", "Movie", "Year");
    }

    private void query(JTable table, String sql, String parameter, String... columns) {
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setString(1, parameter);
            try (ResultSet rs = ps.executeQuery()) {
                java.util.List<Object[]> rows = new java.util.ArrayList<>();
                while (rs.next()) {
                    Object[] row = new Object[columns.length];
                    for (int i = 0; i < columns.length; i++) row[i] = rs.getObject(i + 1);
                    rows.add(row);
                }
                setRows(table, columns, rows);
            }
        } catch (SQLException e) { sqlError(e); }
    }

    private void movieDetails(int movieId) {
        String sql = "SELECT name, year FROM movie WHERE id=?";
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setInt(1, movieId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) { message("Movie not found."); return; }
                StringBuilder s = new StringBuilder(rs.getString("name") + " (" + rs.getString("year") + ")\n\n");
                s.append("DIRECTORS\n").append(listForMovie(
                    "SELECT d.fname || ' ' || d.lname FROM directors d " +
                    "JOIN movie_directors md ON md.did=d.id WHERE md.mid=? ORDER BY d.lname", movieId));
                s.append("\nCAST\n").append(listForMovie(
                    "SELECT a.fname || ' ' || a.lname || COALESCE(' as ' || c.role, '') " +
                    "FROM casts c JOIN actor a ON a.id=c.pid WHERE c.mid=? " +
                    "ORDER BY a.lname, a.fname LIMIT 40", movieId));
                s.append("\nGENRES\n").append(listForMovie(
                    "SELECT genre FROM genre WHERE mid=? ORDER BY genre", movieId));
                JTextArea area = new JTextArea(s.toString(), 22, 60);
                area.setEditable(false);
                area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
                JOptionPane.showMessageDialog(frame, new JScrollPane(area),
                    "Movie details", JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (SQLException e) { sqlError(e); }
    }

    private String listForMovie(String sql, int movieId) throws SQLException {
        StringBuilder result = new StringBuilder();
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setInt(1, movieId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.append("  • ").append(rs.getString(1)).append("\n");
            }
        }
        return result.length() == 0 ? "  (No records found)\n" : result.toString();
    }

    private void actorMovies(int actorId, String name) {
        showRelated("Movies featuring " + name,
            "SELECT m.name, m.year, c.role FROM casts c JOIN movie m ON m.id=c.mid " +
            "WHERE c.pid=? ORDER BY m.year DESC, m.name LIMIT 100",
            actorId, "Movie", "Year", "Role");
    }

    private void directorMovies(int directorId, String name) {
        showRelated("Movies directed by " + name,
            "SELECT m.name, m.year FROM movie_directors md JOIN movie m ON m.id=md.mid " +
            "WHERE md.did=? ORDER BY m.year DESC, m.name LIMIT 100",
            directorId, "Movie", "Year");
    }

    private void showRelated(String title, String sql, int id, String... columns) {
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                java.util.List<Object[]> rows = new java.util.ArrayList<>();
                while (rs.next()) {
                    Object[] row = new Object[columns.length];
                    for (int i = 0; i < columns.length; i++) row[i] = rs.getObject(i + 1);
                    rows.add(row);
                }
                JTable t = table();
                setRows(t, columns, rows);
                JScrollPane scroll = new JScrollPane(t);
                scroll.setPreferredSize(new Dimension(650, 350));
                JOptionPane.showMessageDialog(frame, scroll, title, JOptionPane.INFORMATION_MESSAGE);
            }
        } catch (SQLException e) { sqlError(e); }
    }

    private void message(String text) {
        JOptionPane.showMessageDialog(frame, text);
    }

    private void sqlError(SQLException e) {
        JOptionPane.showMessageDialog(frame,
            "Query failed:\n" + e.getMessage() +
            "\n\nCheck that your table and column names match the expected schema.",
            "Database error", JOptionPane.ERROR_MESSAGE);
    }
}
