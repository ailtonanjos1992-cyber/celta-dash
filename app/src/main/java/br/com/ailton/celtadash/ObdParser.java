package br.com.ailton.celtadash;

/** Interpreta as respostas de texto do ELM327 (modo 01). */
final class ObdParser {
    private ObdParser() {}

    /** Retorna os bytes de dados do PID, ou null se a resposta não os contiver. */
    static int[] data(String response, String pid, int count) {
        String prefix = "41" + pid;
        for (String line : response.split("[\\r\\n]+")) {
            String hex = line.replaceAll("\\s", "").toUpperCase(java.util.Locale.ROOT);
            int at = hex.indexOf(prefix);
            int start = at + prefix.length();
            if (at < 0 || hex.length() < start + count * 2) continue;
            int[] out = new int[count];
            try {
                for (int i = 0; i < count; i++) {
                    out[i] = Integer.parseInt(hex.substring(start + i * 2, start + i * 2 + 2), 16);
                }
            } catch (NumberFormatException e) {
                continue;
            }
            return out;
        }
        return null;
    }

    static Integer rpm(String r) {
        int[] d = data(r, "0C", 2);
        return d == null ? null : (d[0] * 256 + d[1]) / 4;
    }

    static Integer speed(String r) {
        int[] d = data(r, "0D", 1);
        return d == null ? null : d[0];
    }

    static Integer coolant(String r) {
        int[] d = data(r, "05", 1);
        return d == null ? null : d[0] - 40;
    }
}
