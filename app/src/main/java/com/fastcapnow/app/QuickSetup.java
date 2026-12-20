package com.fastcapnow.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.widget.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class QuickSetup {
    static final int PICK_FOLDER = 42;
    private final Activity host;
    private final SharedPreferences prefs;

    QuickSetup(Activity activity,SharedPreferences preferences) {
        host = activity;
        prefs = preferences;
    }

    private Spinner options(LinearLayout form,String title,List<String> items,int checked) {
        TextView label = new TextView(host);
        label.setText(title);
        label.setTextColor(0xff9de7cc);
        form.addView(label);
        Spinner menu = new Spinner(host);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        menu.setAdapter(adapter);
        menu.setSelection(checked);
        form.addView(menu,-1,(int)(48*host.getResources().getDisplayMetrics().density));
        return menu;
    }

    private CheckBox check(LinearLayout form,String text,boolean checked) {
        CheckBox option = new CheckBox(host);
        option.setText(text);
        option.setChecked(checked);
        form.addView(option);
        return option;
    }

    void show(Runnable apply) {
        LinearLayout form = new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(20*host.getResources().getDisplayMetrics().density);
        form.setPadding(pad,pad/2,pad,pad/2);
        ScrollView scroll = new ScrollView(host);
        scroll.addView(form);
        String current = prefs.getString("destination",MediaDestination.LOCAL);
        List<String> locations = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        locations.add("App folder · removed on uninstall");
        keys.add(MediaDestination.LOCAL);
        if (Build.VERSION.SDK_INT>=29) {
            locations.add("Gallery · nekoCapture");
            keys.add(MediaDestination.GALLERY);
        }
        if (current.startsWith("content:")) {
            locations.add(new MediaDestination(host,prefs).label());
            keys.add(current);
        }
        locations.add("Choose a folder…");
        keys.add("pick");
        Spinner output = options(form,"Save photos and videos to",locations,Math.max(0,keys.indexOf(current)));
        Spinner mode = options(form,"Open in",Arrays.asList("Photo","Video"),prefs.getBoolean("startVideo",false)?1:0);
        Spinner codec = options(form,"Video format",Arrays.asList("H.264 · compatibility","H.265 · HEVC"),
                prefs.getBoolean("hevc",false)?1:0);
        Spinner rate = options(form,"Preferred video rate",Arrays.asList("30 fps","60 fps if supported"),
                prefs.getInt("rate",30)==60?1:0);
        CheckBox sound = check(form,"Record microphone audio",prefs.getBoolean("audio",false));
        CheckBox level = check(form,"Show level",prefs.getBoolean("level",true));
        CheckBox grid = check(form,"Show thirds grid",prefs.getBoolean("grid",false));
        TextView hint = new TextView(host);
        hint.setText("You can change these later in Settings. Choose a local folder to keep files offline.");
        form.addView(hint);
        new AlertDialog.Builder(host).setTitle("Set up nekoCapture").setView(scroll)
            .setCancelable(false).setNegativeButton("Keep current",(dialog,i) ->
                prefs.edit().putBoolean("setup",true).apply())
            .setPositiveButton("Apply",(dialog,i) -> {
                String location = keys.get(output.getSelectedItemPosition());
                SharedPreferences.Editor changes = prefs.edit().putBoolean("setup",true)
                    .putBoolean("startVideo",mode.getSelectedItemPosition()==1)
                    .putBoolean("hevc",codec.getSelectedItemPosition()==1)
                    .putInt("rate",rate.getSelectedItemPosition()==1 ? 60 : 30)
                    .putBoolean("audio",sound.isChecked()).putBoolean("level",level.isChecked())
                    .putBoolean("grid",grid.isChecked());
                if (!location.equals("pick")) changes.putString("destination",location);
                changes.apply();
                if (location.equals("pick")) {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                    try { host.startActivityForResult(intent,PICK_FOLDER); return; }
                    catch (android.content.ActivityNotFoundException e) {
                        Toast.makeText(host,"No folder picker · kept previous location",Toast.LENGTH_LONG).show();
                    }
                }
                apply.run();
            }).show();
    }

    void folderResult(int result,Intent data) {
        Uri uri = data==null ? null : data.getData();
        if (result==Activity.RESULT_OK && uri!=null) {
            try {
                host.getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                prefs.edit().putString("destination",uri.toString()).apply();
                return;
            } catch (SecurityException ignored) {}
        }
        Toast.makeText(host,"Kept previous save location",Toast.LENGTH_LONG).show();
    }
}
