package chat;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.imageio.ImageIO;
import java.util.zip.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
public class chat_client extends JFrame {

    static Socket s;
    static DataInputStream dis;
    static DataOutputStream dout;

    private JPanel chatPanel;
    private JTextField msgField;
    private JScrollPane scrollPane;
    private File selectedFile = null;

    public chat_client() {
        setTitle("PhanMemChatOnline - Client");
        setSize(420, 520);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        chatPanel = new JPanel();
        chatPanel.setLayout(new BoxLayout(chatPanel, BoxLayout.Y_AXIS));
        chatPanel.setBackground(new Color(245, 245, 245));

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(new Color(245, 245, 245));
        wrap.add(chatPanel, BorderLayout.NORTH);

        scrollPane = new JScrollPane(wrap);
        scrollPane.setBorder(null);
        add(scrollPane, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(new EmptyBorder(5, 5, 5, 5));

        msgField = new JTextField();
        JButton attachBtn = new JButton("+");
        JButton sendBtn = new JButton("Send");

        JPanel right = new JPanel(new GridLayout(1, 2, 2, 0));
        right.add(attachBtn);
        right.add(sendBtn);

        bottom.add(msgField, BorderLayout.CENTER);
        bottom.add(right, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        sendBtn.addActionListener(e -> sendMessage());
        msgField.addActionListener(e -> sendMessage());
        attachBtn.addActionListener(e -> chooseFile());

        setVisible(true);
        startClient();
    }

    private void chooseFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            String name = file.getName().toLowerCase();
            if (name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")) {
                sendImage(file);
            } else {
                selectedFile = file;
                msgField.setText("[File/Folder: " + file.getName() + "]");
                msgField.setEditable(false);
            }
        }
    }

    private void sendImage(File file) {
        new Thread(() -> {
            try {
                BufferedImage img = ImageIO.read(file);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(img, "png", baos);
                byte[] bytes = baos.toByteArray();
                dout.writeInt(3);
                dout.writeUTF(file.getName());
                dout.writeInt(bytes.length);
                dout.write(bytes);
                addImage(img, true, file.getName());
            } catch (Exception e) { e.printStackTrace(); }
        }).start();
    }

    private void sendMessage() {
        try {
            if (selectedFile != null) {
                new Thread(() -> {
                    try {
                        File fileToSend = selectedFile;
                        // Nếu là thư mục, nén nó lại trước
                        if (fileToSend.isDirectory()) {
                            File zipFile = new File(fileToSend.getName() + ".zip");
                            zipFolder(fileToSend, zipFile);
                            fileToSend = zipFile;
                        }

                        dout.writeInt(2);
                        dout.writeUTF(fileToSend.getName());
                        dout.writeLong(fileToSend.length());

                        FileInputStream fis = new FileInputStream(fileToSend);
                        byte[] buffer = new byte[4096];
                        int read;
                        while ((read = fis.read(buffer)) > 0) {
                            dout.write(buffer, 0, read);
                        }
                        dout.flush();
                        fis.close();
                        
                        addMessage(fileToSend.getName(), true, true);
                        resetInput();
                    } catch (Exception e) { e.printStackTrace(); }
                }).start();
            } else {
                String msg = msgField.getText().trim();
                if (msg.isEmpty()) return;
                dout.writeInt(1);
                dout.writeUTF(msg);
                dout.flush();
                addMessage(msg, true, false);
                msgField.setText("");
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void resetInput() {
        selectedFile = null;
        msgField.setText("");
        msgField.setEditable(true);
    }

    private void addMessage(String text, boolean right, boolean isFile) {
        JPanel line = new JPanel(new FlowLayout(right ? FlowLayout.RIGHT : FlowLayout.LEFT, 5, 2));
        line.setOpaque(false);
        JPanel bubble = new RoundedPanel(right ? new Color(220, 248, 198) : Color.WHITE);
        bubble.setLayout(new FlowLayout(FlowLayout.LEFT, 10, 5));
        
        JLabel label = new JLabel(isFile ? "📁 " + text : text);
        bubble.add(label);

        if (isFile) {
            JButton download = new JButton("⬇");
            download.setFocusPainted(false);
            download.addActionListener(e -> {
                try {
                    JFileChooser chooser = new JFileChooser();
                    chooser.setSelectedFile(new File(text));
                    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                        Files.copy(new File(text).toPath(), chooser.getSelectedFile().toPath(), StandardCopyOption.REPLACE_EXISTING);
                        JOptionPane.showMessageDialog(null, "Đã tải xuống thành công!");
                    }
                } catch (Exception ex) { JOptionPane.showMessageDialog(null, "Lỗi: Không tìm thấy file nguồn!"); }
            });
            bubble.add(download);
        }

        line.add(bubble);
        chatPanel.add(line);
        chatPanel.revalidate();
        scrollPane.getVerticalScrollBar().setValue(scrollPane.getVerticalScrollBar().getMaximum());
    }

    private void addImage(BufferedImage img, boolean right, String name) {
        ImageIcon icon = new ImageIcon(img.getScaledInstance(200, -1, Image.SCALE_SMOOTH));
        JPanel line = new JPanel(new FlowLayout(right ? FlowLayout.RIGHT : FlowLayout.LEFT, 5, 2));
        line.setOpaque(false);
        JPanel bubble = new RoundedPanel(right ? new Color(220, 248, 198) : Color.WHITE);
        bubble.add(new JLabel(icon));
        line.add(bubble);
        chatPanel.add(line);
        chatPanel.revalidate();
    }

    private void startClient() {
        new Thread(() -> {
            try {
                s = new Socket("127.0.0.1", 1201);
                dis = new DataInputStream(s.getInputStream());
                dout = new DataOutputStream(s.getOutputStream());
                while (true) {
                    int type = dis.readInt();
                    if (type == 1) {
                        addMessage(dis.readUTF(), false, false);
                    } else if (type == 2) {
                        String name = dis.readUTF();
                        long size = dis.readLong();
                        String fileName = "Client_" + name;
                        FileOutputStream fos = new FileOutputStream(fileName);
                        byte[] buffer = new byte[4096];
                        int read;
                        long remain = size;
                        while (remain > 0 && (read = dis.read(buffer, 0, (int) Math.min(buffer.length, remain))) > 0) {
                            remain -= read;
                            fos.write(buffer, 0, read);
                        }
                        fos.close();
                        addMessage(fileName, false, true);
                    } else if (type == 3) {
                        String name = dis.readUTF();
                        int len = dis.readInt();
                        byte[] imgBytes = new byte[len];
                        dis.readFully(imgBytes);
                        addImage(ImageIO.read(new ByteArrayInputStream(imgBytes)), false, name);
                    }
                }
            } catch (Exception e) { e.printStackTrace(); }
        }).start();
    }

    private void zipFolder(File folder, File zipFile) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile))) {
            zipFile(folder, folder.getName(), zos);
        }
    }

    private void zipFile(File file, String name, ZipOutputStream zos) throws IOException {
        if (file.isDirectory()) {
            if (!name.endsWith("/")) name += "/";
            zos.putNextEntry(new ZipEntry(name));
            zos.closeEntry();
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) zipFile(child, name + child.getName(), zos);
            }
            return;
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            zos.putNextEntry(new ZipEntry(name));
            byte[] buffer = new byte[4096];
            int len;
            while ((len = fis.read(buffer)) > 0) zos.write(buffer, 0, len);
            zos.closeEntry();
        }
    }

    class RoundedPanel extends JPanel {
        Color bg;
        RoundedPanel(Color bg) { this.bg = bg; setOpaque(false); }
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
            super.paintComponent(g);
        }
    }

    public static void main(String[] args) { new chat_client(); }
}