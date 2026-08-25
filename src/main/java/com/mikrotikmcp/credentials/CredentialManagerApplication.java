package com.mikrotikmcp.credentials;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.SQLException;

/** Simple local CRUD GUI for the SQLite router profile database. */
public final class CredentialManagerApplication {

    private final CredentialDatabase database;
    private final JFrame frame = new JFrame("MikroTik MCP - Router Credentials");
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID", "Name", "Host", "Transport", "Port", "Username", "Auth"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private final JTextField nameField = new JTextField();
    private final JTextField hostField = new JTextField();
    private final JTextField portField = new JTextField("22");
    private final JTextField usernameField = new JTextField();
    private final JComboBox<String> transportField = new JComboBox<>(new String[]{"SSH", "API", "REST"});
    private final JComboBox<String> authTypeField = new JComboBox<>(new String[]{"PASSWORD", "SSH_KEY"});
    private final JPasswordField passwordField = new JPasswordField();
    private final JTextField privateKeyPathField = new JTextField();
    private final JPasswordField privateKeyPassphraseField = new JPasswordField();
    private final JCheckBox verifyTlsField = new JCheckBox("Verify TLS certificate", true);
    private Long selectedId;

    private CredentialManagerApplication(CredentialDatabase database) {
        this.database = database;
        buildUi();
        refresh();
    }

    public static void main(String[] args) {
        javax.swing.SwingUtilities.invokeLater(() -> {
            try {
                new CredentialManagerApplication(CredentialDatabase.openDefault()).show();
            }
            catch (Exception exception) {
                JOptionPane.showMessageDialog(null, exception.getMessage(),
                        "Could not open credential database", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void buildUi() {
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                try {
                    database.close();
                }
                catch (SQLException exception) {
                    // The window is already closing; there is no UI action left to take.
                }
            }
        });
        frame.setSize(1050, 620);
        frame.setLocationByPlatform(true);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                loadSelected();
            }
        });

        JPanel buttons = new JPanel(new GridLayout(1, 4, 8, 0));
        JButton newButton = new JButton("New");
        JButton saveButton = new JButton("Save");
        JButton deleteButton = new JButton("Delete");
        JButton refreshButton = new JButton("Refresh");
        newButton.addActionListener(event -> clearForm());
        saveButton.addActionListener(event -> save());
        deleteButton.addActionListener(event -> delete());
        refreshButton.addActionListener(event -> refresh());
        buttons.add(newButton);
        buttons.add(saveButton);
        buttons.add(deleteButton);
        buttons.add(refreshButton);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        int row = 0;
        addField(form, row++, "Profile name", nameField);
        addField(form, row++, "Host", hostField);
        addField(form, row++, "Port", portField);
        addField(form, row++, "Username", usernameField);
        addField(form, row++, "Transport", transportField);
        addField(form, row++, "Authentication", authTypeField);
        addField(form, row++, "Password", passwordField);
        addField(form, row++, "Private key path", privateKeyPathField);
        addField(form, row++, "Key passphrase", privateKeyPassphraseField);
        GridBagConstraints check = new GridBagConstraints();
        check.gridx = 1;
        check.gridy = row;
        check.anchor = GridBagConstraints.WEST;
        check.insets = new Insets(4, 4, 4, 4);
        form.add(verifyTlsField, check);

        JPanel right = new JPanel(new BorderLayout(0, 8));
        right.add(form, BorderLayout.CENTER);
        right.add(buttons, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(table),
                right);
        split.setDividerLocation(500);
        frame.add(split, BorderLayout.CENTER);
    }

    private static void addField(JPanel panel, int row, String label, java.awt.Component field) {
        GridBagConstraints labelConstraints = new GridBagConstraints();
        labelConstraints.gridx = 0;
        labelConstraints.gridy = row;
        labelConstraints.anchor = GridBagConstraints.WEST;
        labelConstraints.insets = new Insets(4, 4, 4, 8);
        panel.add(new JLabel(label), labelConstraints);

        GridBagConstraints fieldConstraints = new GridBagConstraints();
        fieldConstraints.gridx = 1;
        fieldConstraints.gridy = row;
        fieldConstraints.weightx = 1;
        fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
        fieldConstraints.insets = new Insets(4, 4, 4, 4);
        panel.add(field, fieldConstraints);
    }

    private void show() {
        frame.setVisible(true);
    }

    private void refresh() {
        try {
            tableModel.setRowCount(0);
            for (CredentialRecord record : database.findAll()) {
                tableModel.addRow(new Object[]{record.id(), record.name(), record.host(), record.transport(),
                        record.port(), record.username(), record.authenticationType()});
            }
        }
        catch (SQLException exception) {
            showError(exception);
        }
    }

    private void loadSelected() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        Long id = ((Number) tableModel.getValueAt(row, 0)).longValue();
        try {
            CredentialRecord record = database.findAll().stream()
                    .filter(candidate -> candidate.id().equals(id))
                    .findFirst()
                    .orElseThrow();
            selectedId = record.id();
            nameField.setText(record.name());
            hostField.setText(record.host());
            portField.setText(String.valueOf(record.port()));
            usernameField.setText(record.username());
            transportField.setSelectedItem(record.transport());
            authTypeField.setSelectedItem(record.authenticationType());
            passwordField.setText(record.password() == null ? "" : record.password());
            privateKeyPathField.setText(record.privateKeyPath() == null ? "" : record.privateKeyPath());
            privateKeyPassphraseField.setText(
                    record.privateKeyPassphrase() == null ? "" : record.privateKeyPassphrase());
            verifyTlsField.setSelected(record.verifyTlsCertificate());
        }
        catch (Exception exception) {
            showError(exception);
        }
    }

    private void save() {
        try {
            CredentialRecord record = new CredentialRecord(
                    selectedId,
                    required(nameField, "Profile name"),
                    required(hostField, "Host"),
                    String.valueOf(transportField.getSelectedItem()),
                    Integer.parseInt(required(portField, "Port")),
                    required(usernameField, "Username"),
                    String.valueOf(authTypeField.getSelectedItem()),
                    new String(passwordField.getPassword()),
                    privateKeyPathField.getText().trim(),
                    new String(privateKeyPassphraseField.getPassword()),
                    verifyTlsField.isSelected());
            database.save(record);
            refresh();
            clearForm();
        }
        catch (Exception exception) {
            showError(exception);
        }
    }

    private void delete() {
        if (selectedId == null) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(frame,
                "Delete the selected credential profile?", "Confirm delete", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            database.delete(selectedId);
            clearForm();
            refresh();
        }
        catch (SQLException exception) {
            showError(exception);
        }
    }

    private void clearForm() {
        selectedId = null;
        table.clearSelection();
        nameField.setText("");
        hostField.setText("");
        portField.setText("22");
        usernameField.setText("");
        transportField.setSelectedItem("SSH");
        authTypeField.setSelectedItem("PASSWORD");
        passwordField.setText("");
        privateKeyPathField.setText("");
        privateKeyPassphraseField.setText("");
        verifyTlsField.setSelected(true);
    }

    private static String required(JTextField field, String label) {
        String value = field.getText().trim();
        if (value.isBlank()) {
            throw new IllegalArgumentException(label + " is required");
        }
        return value;
    }

    private void showError(Exception exception) {
        JOptionPane.showMessageDialog(frame, exception.getMessage(), "Operation failed", JOptionPane.ERROR_MESSAGE);
    }
}
