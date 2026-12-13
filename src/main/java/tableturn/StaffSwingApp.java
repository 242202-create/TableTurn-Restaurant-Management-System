package tableturn;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

/** Small Java Swing staff dashboard that delegates business operations to Store. */
public final class StaffSwingApp extends JFrame {
    // Same palette as the web UI (web/style.css): espresso header, maroon actions, brushed gold, warm ivory.
    private static final Color MAROON = new Color(0x7B1E2B);
    private static final Color NIGHT = new Color(0x2A1A1D);
    private static final Color GOLD = new Color(0xB8893B);
    private static final Color BLUE = new Color(0x3B5F8A);
    private static final Color GREEN = new Color(0x3D7A57);
    private static final Color RED = new Color(0xB3261E);
    private static final Color BG = new Color(0xF6F2EA);
    private static final Color CARD = new Color(0xFFFDF9);
    private static final Color INK = new Color(0x1F1A17);
    private static final Color MUTED = new Color(0x6F655C);
    private static final Color LINE = new Color(0xE7DFD2);
    private static final Color ON_NIGHT = new Color(0xD9CBB8);
    private static final String SERIF = "Georgia";
    private static final String FONT = "Segoe UI";

    private final DefaultListModel<String> orderModel = new DefaultListModel<>();
    private final JList<String> orderList = new JList<>(orderModel);
    private final JLabel statusLabel = new JLabel();
    private final StaffSwingController controller = new StaffSwingController(Store.I);
    private final ChangeObserver changeObserver =
            revision -> SwingUtilities.invokeLater(this::refreshOrders);
    private Store.Session session;

    /** Creates and displays the TableTurn Java Swing staff screen. */
    public StaffSwingApp() {
        super("TableTurn - Java Swing Staff Dashboard");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(880, 560);
        setMinimumSize(new Dimension(680, 420));
        setLocationRelativeTo(null);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);
        root.add(createHeader(), BorderLayout.NORTH);
        root.add(createOrderPanel(), BorderLayout.CENTER);
        root.add(createActions(), BorderLayout.SOUTH);
        setContentPane(root);
        controller.addChangeObserver(changeObserver);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                controller.removeChangeObserver(changeObserver);
            }
        });
        refreshOrders();
    }

    private JPanel createHeader() {
        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setBackground(NIGHT);

        JPanel brand = new JPanel(new GridLayout(2, 1));
        brand.setOpaque(false);
        JLabel product = headerLabel("TableTurn");
        product.setForeground(GOLD);
        JLabel title = new JLabel("Kitchen orders");
        title.setForeground(Color.WHITE);
        title.setFont(new Font(SERIF, Font.BOLD, 24));
        brand.add(product);
        brand.add(title);
        header.add(brand, BorderLayout.WEST);
        header.add(createLoginRow(), BorderLayout.EAST);

        header.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 2, 0, GOLD), new EmptyBorder(14, 18, 14, 18)));
        return header;
    }

    private JPanel createLoginRow() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        panel.setOpaque(false);
        JTextField username = styledField(new JTextField("admin", 10));
        JPasswordField password = styledField(new JPasswordField(10));
        JButton login = button("Log in", GOLD, Color.WHITE);
        login.addActionListener(event -> login(username.getText(), new String(password.getPassword())));
        password.addActionListener(event -> login.doClick());
        panel.add(headerLabel("Username"));
        panel.add(username);
        panel.add(headerLabel("Password"));
        panel.add(password);
        panel.add(login);
        return panel;
    }

    private JPanel createOrderPanel() {
        orderList.setCellRenderer(new OrderRenderer());
        orderList.setBackground(BG);
        orderList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        orderList.setFixedCellHeight(60);
        JScrollPane scroll = new JScrollPane(orderList);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(BG);

        statusLabel.setForeground(MUTED);
        statusLabel.setFont(new Font(FONT, Font.PLAIN, 13));
        statusLabel.setBorder(new EmptyBorder(0, 2, 8, 0));

        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BG);
        panel.setBorder(new EmptyBorder(14, 18, 6, 18));
        panel.add(statusLabel, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createActions() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 12));
        panel.setBackground(CARD);
        panel.setBorder(new MatteBorder(1, 0, 0, 0, LINE));
        JButton refresh = button("Refresh", CARD, INK);
        refresh.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xD6CAB7), 1, true), new EmptyBorder(8, 16, 8, 16)));
        JButton preparing = button("Start preparing", BLUE, Color.WHITE);
        JButton ready = button("Mark ready", MAROON, Color.WHITE);
        refresh.addActionListener(event -> refreshOrders());
        preparing.addActionListener(event -> moveSelected("PREPARING"));
        ready.addActionListener(event -> moveSelected("READY"));
        panel.add(refresh);
        panel.add(preparing);
        panel.add(ready);
        return panel;
    }

    private static JButton button(String text, Color background, Color foreground) {
        JButton button = new JButton(text);
        button.setUI(new BasicButtonUI()); // lets the colours show on every look-and-feel
        button.setBackground(background);
        button.setForeground(foreground);
        button.setFont(new Font(FONT, Font.BOLD, 13));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(new EmptyBorder(9, 16, 9, 16));
        return button;
    }

    private static <T extends JTextField> T styledField(T field) {
        field.setFont(new Font(FONT, Font.PLAIN, 13));
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x5A4146), 1, true), new EmptyBorder(6, 8, 6, 8)));
        return field;
    }

    private static JLabel headerLabel(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(ON_NIGHT);
        label.setFont(new Font(FONT, Font.PLAIN, 12));
        return label;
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
            statusLabel.setText("Log in with a staff account to see orders.");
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
        statusLabel.setText(orderModel.size() + " orders. Select one, then change its status below.");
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

    private static Color statusColor(String status) {
        switch (status) {
            case "PENDING":
                return GOLD;
            case "ACCEPTED":
            case "PREPARING":
                return BLUE;
            case "READY":
                return GREEN;
            case "CANCELLED":
                return RED;
            default:
                return new Color(0x9C9188);
        }
    }

    /** Draws each order row as a small ticket with a coloured status stripe, like the web kitchen board. */
    private static final class OrderRenderer extends JPanel implements ListCellRenderer<String> {
        private final JLabel number = new JLabel();
        private final JLabel details = new JLabel();
        private final JLabel status = new JLabel();
        private Color stripe = LINE;

        OrderRenderer() {
            super(new BorderLayout(14, 0));
            setBorder(BorderFactory.createCompoundBorder(
                    new MatteBorder(0, 0, 6, 0, BG), new EmptyBorder(8, 18, 8, 14)));
            number.setFont(new Font(FONT, Font.BOLD, 17));
            number.setForeground(INK);
            details.setFont(new Font(FONT, Font.PLAIN, 13));
            status.setFont(new Font(FONT, Font.BOLD, 12));
            status.setOpaque(true);
            status.setBorder(new EmptyBorder(3, 9, 3, 9));
            add(number, BorderLayout.WEST);
            add(details, BorderLayout.CENTER);
            add(status, BorderLayout.EAST);
        }

        /**
         * Splits the "#id | status | payment | customer" row text into ticket parts.
         *
         * @return this panel configured for the given row
         */
        @Override
        public Component getListCellRendererComponent(JList<? extends String> list, String value,
                int index, boolean isSelected, boolean cellHasFocus) {
            String[] parts = value.split(" \\| ");
            boolean order = parts.length >= 4;
            number.setText(order ? parts[0] : "");
            details.setText(order ? parts[3] + "    " + parts[2] : value);
            details.setForeground(order ? MUTED : INK);
            status.setText(order ? parts[1] : "");
            status.setVisible(order);
            stripe = order ? statusColor(parts[1]) : LINE;
            status.setBackground(stripe);
            status.setForeground(Color.WHITE);
            setBackground(isSelected ? new Color(0xF5ECD9) : CARD);
            return this;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            graphics.setColor(stripe);
            graphics.fillRect(0, 0, 5, getHeight() - 6);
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
