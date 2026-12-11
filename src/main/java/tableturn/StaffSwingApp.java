package tableturn;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

/** Small Java Swing staff dashboard that delegates business operations to Store. */
public final class StaffSwingApp extends JFrame {
    private final DefaultListModel<String> orderModel = new DefaultListModel<>();
    private final JList<String> orderList = new JList<>(orderModel);
    private final StaffSwingController controller = new StaffSwingController(Store.I);
    private final ChangeObserver changeObserver =
            revision -> SwingUtilities.invokeLater(this::refreshOrders);
    private Store.Session session;

    /** Creates and displays the TableTurn Java Swing staff screen. */
    public StaffSwingApp() {
        super("TableTurn - Java Swing Staff Dashboard");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(760, 480);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(8, 8));
        add(createToolbar(), BorderLayout.NORTH);
        add(new JScrollPane(orderList), BorderLayout.CENTER);
        add(createActions(), BorderLayout.SOUTH);
        controller.addChangeObserver(changeObserver);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                controller.removeChangeObserver(changeObserver);
            }
        });
        refreshOrders();
    }

    private JPanel createToolbar() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JTextField username = new JTextField("admin", 12);
        JPasswordField password = new JPasswordField(12);
        JButton login = new JButton("Staff Login");
        login.addActionListener(event -> login(username.getText(), new String(password.getPassword())));
        panel.add(new JLabel("Username:"));
        panel.add(username);
        panel.add(new JLabel("Password:"));
        panel.add(password);
        panel.add(login);
        return panel;
    }

    private JPanel createActions() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton refresh = new JButton("Refresh");
        JButton preparing = new JButton("Set PREPARING");
        JButton ready = new JButton("Set READY");
        refresh.addActionListener(event -> refreshOrders());
        preparing.addActionListener(event -> moveSelected("PREPARING"));
        ready.addActionListener(event -> moveSelected("READY"));
        panel.add(refresh);
        panel.add(preparing);
        panel.add(ready);
        return panel;
    }

    private void login(String username, String password) {
        try {
            session = controller.login(username.trim(), password);
            JOptionPane.showMessageDialog(this, "Login successful");
            refreshOrders();
        } catch (ApiException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Login failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void refreshOrders() {
        orderModel.clear();
        if (session == null) {
            orderModel.addElement("Login required");
            return;
        }
        List<Object> orders = controller.staffOrders();
        for (Object object : orders) {
            if (object instanceof java.util.Map) {
                java.util.Map<?, ?> order = (java.util.Map<?, ?>) object;
                orderModel.addElement("#" + order.get("id") + " | " + order.get("status")
                        + " | " + order.get("paymentStatus") + " | " + order.get("customerName"));
            }
        }
    }

    private void moveSelected(String nextStatus) {
        if (session == null) {
            JOptionPane.showMessageDialog(this, "Login first");
            return;
        }
        int index = orderList.getSelectedIndex();
        if (index < 0) {
            JOptionPane.showMessageDialog(this, "Select an order");
            return;
        }
        String selected = orderModel.get(index);
        int hash = selected.indexOf(" ");
        if (hash < 1 || !selected.startsWith("#")) return;
        int id = Integer.parseInt(selected.substring(1, hash));
        try {
            controller.setStatus(id, nextStatus, session.role());
            refreshOrders();
        } catch (ApiException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Status update failed",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Starts the Swing staff dashboard.
     *
     * @param args unused command-line arguments
     */
    public static void main(String[] args) {
        Store.I.load();
        SwingUtilities.invokeLater(() -> new StaffSwingApp().setVisible(true));
    }
}
