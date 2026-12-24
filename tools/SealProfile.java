import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.PasswordBasedDecrypter;
import com.nimbusds.jose.crypto.PasswordBasedEncrypter;
import javax.swing.*;
import java.awt.GridLayout;
import java.nio.file.*;
import java.util.Arrays;
import java.util.regex.Pattern;

/** Optional local migration helper. No network, credentials in arguments or plaintext output. */
public final class SealProfile {
    private static final String TYPE = "application/pj-profile-v1+json";

    public static void main(String[] args) {
        try {
            Path downloads = Path.of(System.getProperty("user.home"), "Downloads");
            JFileChooser chooser = new JFileChooser(downloads.toFile());
            chooser.setDialogTitle("PJ’s Ledger — select your original profile locally");
            chooser.setSelectedFile(downloads.resolve("PJ-Ledger-Codex.txt").toFile());
            if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return;
            Path file = chooser.getSelectedFile().toPath();
            if (Files.size(file) > 8 * 1024 * 1024) throw new IllegalArgumentException();
            String source = Files.readString(file);
            var marker = Pattern.compile("(?m)^\\s*\\{\\s*\\\"schemaVersion\\\"\\s*:").matcher(source);
            if (!marker.find()) throw new IllegalArgumentException();
            String json = source.substring(marker.start(), source.lastIndexOf('}') + 1).strip();
            if (!json.contains("\"employment\"") || !json.contains("\"assets\"")) throw new IllegalArgumentException();
            byte[] plain = json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            boolean normalize = args.length == 1 && args[0].equals("--normalize");
            if (normalize) {
                // Only the optional desktop migration invocation needs the compiled app classes.
                Object companion = Class.forName("com.pj.ledger.data.backup.Profile").getField("Companion").get(null);
                plain = (byte[]) companion.getClass().getMethod("normalize", byte[].class).invoke(companion, (Object) plain);
            }
            JPasswordField first = new JPasswordField(32);
            JPasswordField second = new JPasswordField(32);
            JPanel panel = new JPanel(new GridLayout(0, 1, 0, 8));
            panel.add(new JLabel("New file passphrase (12–256 characters). Keep it for your phone."));
            panel.add(first);
            panel.add(new JLabel("Repeat passphrase"));
            panel.add(second);
            while (true) {
                if (JOptionPane.showConfirmDialog(null, panel, "PJ’s Ledger — encrypt locally",
                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
                char[] a = first.getPassword(), b = second.getPassword();
                first.setText("");
                second.setText("");
                try {
                    if (a.length < 12 || a.length > 256 || !Arrays.equals(a, b)) {
                        JOptionPane.showMessageDialog(null, "Use matching passphrases of 12–256 characters.");
                        continue;
                    }
                    JWEHeader header = new JWEHeader.Builder(JWEAlgorithm.PBES2_HS512_A256KW,
                            EncryptionMethod.A256GCM).contentType(TYPE).build();
                    JWEObject encrypted = new JWEObject(header, new Payload(plain));
                    encrypted.encrypt(new PasswordBasedEncrypter(new String(a), 16, 220000));
                    String encoded = encrypted.serialize();
                    if (encoded.length() > 8 * 1024 * 1024) throw new IllegalArgumentException();
                    JWEObject check = JWEObject.parse(encoded);
                    check.decrypt(new PasswordBasedDecrypter(new String(b)));
                    if (!Arrays.equals(plain, check.getPayload().toBytes())) throw new IllegalStateException();
                    Path output = Files.createTempFile(downloads, normalize ? "ledger-corrected-" : "ledger-profile-", ".json.enc");
                    Files.writeString(output, encoded);
                    if (!Files.readString(output).equals(encoded)) throw new IllegalStateException();
                    Arrays.fill(plain, (byte) 0);
                    System.out.println(output.getFileName());
                    return;
                } finally {
                    Arrays.fill(a, '\0');
                    Arrays.fill(b, '\0');

                }
            }
        } catch (Exception | LinkageError failure) {
            System.err.println("No verified profile produced. Check the source format and local storage.");
            System.exit(1);
        }
    }
}
