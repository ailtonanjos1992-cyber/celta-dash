package br.com.ailton.celtadash;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final String KEY_DEVICE = "device";

    private TextView status, rpm, speed, coolant, volts;
    private ObdClient client;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(24, 16, 24, 16);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        status = text(18, Color.LTGRAY);
        status.setGravity(Gravity.START);
        top.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        Button choose = new Button(this);
        choose.setText("Escolher OBD");
        choose.setOnClickListener(v -> chooseDevice());
        top.addView(choose);
        root.addView(top);

        LinearLayout first = new LinearLayout(this);
        speed = gauge(first, "km/h");
        rpm = gauge(first, "RPM");
        root.addView(first, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout second = new LinearLayout(this);
        coolant = gauge(second, "Motor °C");
        volts = gauge(second, "Bateria");
        root.addView(second, new LinearLayout.LayoutParams(-1, 0, 1));

        setContentView(root);
    }

    @Override
    protected void onStart() {
        super.onStart();
        String address = getPreferences(MODE_PRIVATE).getString(KEY_DEVICE, null);
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            status.setText("Este aparelho não informa Bluetooth ao Android");
        } else if (!adapter.isEnabled()) {
            status.setText("Ligue o Bluetooth e reabra o app");
        } else if (address == null) {
            status.setText("Pareie o OBD no Android e toque em Escolher OBD");
        } else {
            connect(adapter.getRemoteDevice(address));
        }
    }

    @Override
    protected void onStop() {
        disconnect();
        super.onStop();
    }

    private void chooseDevice() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            status.setText("Bluetooth indisponível ou desligado");
            return;
        }
        List<BluetoothDevice> devices = new ArrayList<>(adapter.getBondedDevices());
        if (devices.isEmpty()) {
            status.setText("Nenhum aparelho pareado");
            return;
        }
        CharSequence[] names = new CharSequence[devices.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = devices.get(i).getName() + "\n" + devices.get(i).getAddress();
        }
        new AlertDialog.Builder(this)
                .setTitle("Aparelhos pareados")
                .setItems(names, (dialog, which) -> {
                    BluetoothDevice d = devices.get(which);
                    getPreferences(MODE_PRIVATE).edit().putString(KEY_DEVICE, d.getAddress()).apply();
                    connect(d);
                })
                .show();
    }

    private void connect(BluetoothDevice device) {
        disconnect();
        client = new ObdClient(device, new ObdClient.Listener() {
            @Override
            public void onStatus(String value) {
                runOnUiThread(() -> status.setText(value));
            }

            @Override
            public void onData(Integer r, Integer s, Integer c, String v) {
                runOnUiThread(() -> {
                    rpm.setText(show(r));
                    speed.setText(show(s));
                    coolant.setText(show(c));
                    volts.setText(v == null || v.isEmpty() ? "--" : v);
                });
            }
        });
        client.start();
    }

    private void disconnect() {
        if (client != null) client.shutdown();
        client = null;
    }

    private static String show(Integer value) {
        return value == null ? "--" : String.valueOf(value);
    }

    private TextView text(int sp, int color) {
        TextView view = new TextView(this);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private TextView gauge(LinearLayout row, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        TextView value = text(80, Color.WHITE);
        value.setText("--");
        box.addView(value);
        box.addView(text(20, Color.rgb(0, 200, 255)));
        ((TextView) box.getChildAt(1)).setText(label);
        row.addView(box, new LinearLayout.LayoutParams(0, -1, 1));
        return value;
    }
}
