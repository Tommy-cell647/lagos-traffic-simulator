package lagostraffic;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.table.DefaultTableModel;

/** Shows two control systems side by side, handling exactly the same traffic. */
final class SimulatorWindow {
    private static final int FRAME_MILLISECONDS = 40;
    private static final Color PANEL = new Color(0x1E2632);
    private static final Color TEXT = new Color(0xE8EDF3);
    private static final Color MUTED = new Color(0x9AA7B6);

    /** One half of the window: a simulation, its map and its live figures. */
    private static final class View {
        final JComboBox<ControlMode> mode = new JComboBox<>(ControlMode.values());
        final NetworkPanel map;
        final JLabel[] values = new JLabel[4];
        final JLabel alerts = new JLabel(" ");
        final JPanel panel = new JPanel(new BorderLayout());
        Simulation simulation;

        View(ControlMode initial, MapView position) {
            map = new NetworkPanel(position);
            mode.setSelectedItem(initial);
            JPanel header = new JPanel(new BorderLayout(0, 6));
            header.setBackground(PANEL);
            header.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
            header.add(mode, BorderLayout.NORTH);
            JPanel figures = new JPanel(new GridLayout(1, 4, 8, 0));
            figures.setOpaque(false);
            String[] names = {"Average delay", "Emergency delay", "Vehicles queuing", "Trips completed"};
            for (int i = 0; i < names.length; i++) {
                JPanel cell = new JPanel(new GridLayout(2, 1));
                cell.setOpaque(false);
                values[i] = label("0", TEXT, Font.BOLD, 20);
                cell.add(values[i]);
                cell.add(label(names[i], MUTED, Font.PLAIN, 12));
                figures.add(cell);
            }
            header.add(figures, BorderLayout.CENTER);
            alerts.setForeground(TEXT);
            alerts.setOpaque(true);
            alerts.setBackground(PANEL);
            alerts.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
            panel.add(header, BorderLayout.NORTH);
            panel.add(map, BorderLayout.CENTER);
            panel.add(alerts, BorderLayout.SOUTH);
        }

        void refresh() {
            RunResult result = simulation.result();
            values[0].setText(String.format(Locale.ROOT, "%.0f s", result.delay()));
            values[1].setText(result.emergencies() == 0 ? "none yet"
                : String.format(Locale.ROOT, "%.0f s", result.emergencyDelay()));
            values[2].setText(String.valueOf(simulation.queuing()));
            values[3].setText(String.valueOf(result.completed()));
            alerts.setText(alertText());
            map.repaint();
        }

        private String alertText() {
            List<String> names = new ArrayList<>();
            for (Road road : simulation.network.roads) {
                if (simulation.congestion.isAlerting(road)) names.add(road.name);
            }
            if (names.isEmpty()) return "No congestion detected";
            String shown = String.join(", ", names.subList(0, Math.min(2, names.size())));
            String more = names.size() > 2 ? " and " + (names.size() - 2) + " more" : "";
            return "Congestion on " + shown + more;
        }
    }

    private final JFrame frame = new JFrame("Lagos traffic light simulator");
    private final MapView position = new MapView();
    private final View left = new View(ControlMode.FIXED, position);
    private final View right = new View(ControlMode.ADAPTIVE_PRIORITY, position);
    private final JPanel maps = new JPanel(new GridLayout(1, 2, 8, 0));
    private final JComboBox<Scenario> scenario = new JComboBox<>(Scenario.values());
    private final JLabel clock = label("00:00", TEXT, Font.BOLD, 18);
    private final JButton pause = new JButton("Pause");
    private final JButton compare = new JButton("Compare");
    private final Random random = new Random();
    private final Timer timer = new Timer(FRAME_MILLISECONDS, e -> tick());
    private DemandGenerator extraTrips;
    private long seed = 1;
    private double speed = 5;
    private double stepsDue;

    static void open() {
        SwingUtilities.invokeLater(() -> {
            useSystemLook();
            SimulatorWindow window = new SimulatorWindow();
            window.build();
            window.frame.setVisible(true);
            window.timer.start();
        });
    }

    static void useSystemLook() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException e) {
            System.err.println("Using the default Java look: " + e.getMessage());
        }
    }

    JFrame build() {
        maps.setBackground(NetworkPanel.BACKGROUND);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.add(controls(), BorderLayout.NORTH);
        frame.add(maps, BorderLayout.CENTER);
        frame.add(legend(), BorderLayout.SOUTH);
        arrange("Both");
        restart();
        showCloseUp();
        scenario.addActionListener(e -> restart());
        left.mode.addActionListener(e -> restart());
        right.mode.addActionListener(e -> restart());
        frame.setMinimumSize(new Dimension(900, 560));
        frame.setSize(1360, 760);
        frame.setLocationRelativeTo(null);
        return frame;
    }

    /** Opens where the flyover comes down before Ebute Metta, close enough to see the vehicles. */
    private void showCloseUp() {
        position.show(1165, 625, MapView.CLOSE_UP);
    }

    private JPanel controls() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        bar.setBackground(PANEL);
        JComboBox<String> layout = new JComboBox<>(new String[] {"Both", "Left", "Right"});
        layout.addActionListener(e -> arrange((String) layout.getSelectedItem()));
        JComboBox<String> speeds = new JComboBox<>(new String[] {"1x", "5x", "20x", "60x"});
        speeds.setSelectedItem("5x");
        speeds.addActionListener(e -> {
            String text = (String) speeds.getSelectedItem();
            speed = Double.parseDouble(text.replace("x", ""));
        });
        pause.addActionListener(e -> {
            if (timer.isRunning()) timer.stop();
            else timer.start();
            pause.setText(timer.isRunning() ? "Pause" : "Resume");
        });
        JButton restart = new JButton("New traffic");
        restart.addActionListener(e -> {
            seed = 1 + random.nextInt(1_000_000);
            restart();
        });
        JButton ambulance = new JButton("Send ambulance");
        ambulance.addActionListener(e -> sendAmbulance());
        compare.addActionListener(e -> runComparison());

        bar.add(clock);
        bar.add(label("Traffic", MUTED, Font.PLAIN, 13));
        bar.add(scenario);
        bar.add(label("Speed", MUTED, Font.PLAIN, 13));
        bar.add(speeds);
        bar.add(label("View", MUTED, Font.PLAIN, 13));
        bar.add(layout);
        JButton zoomIn = new JButton("+");
        zoomIn.addActionListener(e -> zoom(1.4));
        JButton zoomOut = new JButton("-");
        zoomOut.addActionListener(e -> zoom(1 / 1.4));
        JButton wholeMap = new JButton("Whole map");
        wholeMap.addActionListener(e -> position.showAll());
        JButton closeUp = new JButton("Close-up");
        closeUp.addActionListener(e -> showCloseUp());
        bar.add(zoomIn);
        bar.add(zoomOut);
        bar.add(wholeMap);
        bar.add(closeUp);
        bar.add(pause);
        bar.add(restart);
        bar.add(ambulance);
        bar.add(compare);
        return bar;
    }

    private void zoom(double factor) {
        NetworkPanel map = left.panel.getParent() == null ? right.map : left.map;
        map.zoom(factor, map.getWidth() / 2.0, map.getHeight() / 2.0);
    }

    private static JPanel legend() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 6));
        bar.setBackground(PANEL);
        for (CongestionLevel level : CongestionLevel.values()) addKey(bar, new Swatch(level.color), level.label);
        for (VehicleType type : VehicleType.values()) {
            addKey(bar, VehicleIcon.asIcon(type), type.label);
        }
        return bar;
    }

    private static void addKey(JPanel bar, Icon icon, String text) {
        JLabel key = label(text, MUTED, Font.PLAIN, 12);
        key.setIcon(icon);
        key.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 8));
        bar.add(key);
    }

    private record Swatch(Color color) implements Icon {
        @Override
        public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y) {
            g.setColor(color);
            g.fillRect(x, y, 12, 12);
        }

        @Override
        public int getIconWidth() {
            return 12;
        }

        @Override
        public int getIconHeight() {
            return 12;
        }
    }

    private void arrange(String layout) {
        maps.removeAll();
        boolean both = layout.equals("Both");
        maps.setLayout(new GridLayout(1, both ? 2 : 1, 8, 0));
        if (!layout.equals("Right")) maps.add(left.panel);
        if (!layout.equals("Left")) maps.add(right.panel);
        maps.revalidate();
        maps.repaint();
    }

    private void restart() {
        Scenario chosen = (Scenario) scenario.getSelectedItem();
        List<Trip> trips = Simulation.generateTrips(chosen, seed, Comparison.DURATION);
        extraTrips = new DemandGenerator(new RoadNetwork(), chosen, random.nextLong());
        for (View view : List.of(left, right)) {
            ControlMode mode = (ControlMode) view.mode.getSelectedItem();
            view.simulation = new Simulation(chosen, trips, mode.create());
            view.map.show(view.simulation);
        }
        stepsDue = 0;
        refresh();
    }

    private void sendAmbulance() {
        Trip trip = extraTrips.emergencyTrip(left.simulation.time(), VehicleType.AMBULANCE);
        left.simulation.add(trip);
        right.simulation.add(trip);
    }

    private void tick() {
        advance(speed * FRAME_MILLISECONDS / 1000);
    }

    void advance(double seconds) {
        stepsDue += seconds / Simulation.STEP;
        while (stepsDue >= 1 && left.simulation.time() < Comparison.DURATION) {
            left.simulation.step();
            right.simulation.step();
            stepsDue--;
        }
        refresh();
    }

    private void refresh() {
        int seconds = (int) left.simulation.time();
        clock.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
        left.refresh();
        right.refresh();
    }

    /** Runs the same measurements as the "compare" command for the chosen scenario. */
    private void runComparison() {
        Scenario chosen = (Scenario) scenario.getSelectedItem();
        compare.setEnabled(false);
        compare.setText("Comparing...");
        new SwingWorker<Map<ControlMode, List<RunResult>>, Void>() {
            @Override
            protected Map<ControlMode, List<RunResult>> doInBackground() {
                return Comparison.compare(chosen, Comparison.RUNS);
            }

            @Override
            protected void done() {
                compare.setEnabled(true);
                compare.setText("Compare");
                try {
                    showComparison(chosen, get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    JOptionPane.showMessageDialog(frame, "The comparison failed: " + e.getCause(),
                        "Comparison", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void showComparison(Scenario chosen, Map<ControlMode, List<RunResult>> results) {
        DefaultTableModel model = new DefaultTableModel(
            new String[] {"Average of " + Comparison.RUNS + " simulated hours", "Fixed timer",
                "Adaptive", "Change", "Adaptive + priority", "Change"}, 0);
        for (Comparison.Metric metric : Comparison.METRICS) {
            double fixed = metric.average(results.get(ControlMode.FIXED));
            double adaptive = metric.average(results.get(ControlMode.ADAPTIVE));
            double priority = metric.average(results.get(ControlMode.ADAPTIVE_PRIORITY));
            model.addRow(new Object[] {metric.label(), number(fixed), number(adaptive),
                Comparison.change(fixed, adaptive), number(priority), Comparison.change(fixed, priority)});
        }
        JTable table = new JTable(model);
        table.setEnabled(false);
        table.setRowHeight(26);
        table.getColumnModel().getColumn(0).setPreferredWidth(230);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(820, 26 * model.getRowCount() + 30));
        JOptionPane.showMessageDialog(frame, scroll, chosen.label, JOptionPane.PLAIN_MESSAGE);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%,.1f", value);
    }

    private static JLabel label(String text, Color color, int style, int size) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(style, size));
        label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 3));
        return label;
    }
}
