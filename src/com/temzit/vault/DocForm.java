package com.temzit.vault;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.time.LocalDate;
import java.util.*;

/** Dialog to enter or edit a document's title, type, owner and expiry date. */
public class DocForm {
    public interface Done { void onSave(); void onCancel(); void onDelete(); }

    // sentinel labels are localized, so they are read from resources inside show()

    /** Lets the edit form ask its host to pick a replacement file. */
    public interface Replace { void pick(); }
    /** Note under the replace button, updated by the host once a file was chosen. */
    public static TextView replaceNote;

    public static void show(Activity a, Ui ui, List<Store.Doc> all, Store.Doc d, boolean isNew, Done done) {
        show(a, ui, all, d, isNew, done, null);
    }

    public static void show(final Activity a, final Ui ui, final List<Store.Doc> all, final Store.Doc d,
                            final boolean isNew, final Done done, final Replace replace) {
        final String NEW_TYPE = a.getString(R.string.new_type), NEW_OWNER = a.getString(R.string.new_owner);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), ui.dp(0));
        root.setLayoutDirection(Ui.dirOf(a));
        ScrollView sv = new ScrollView(a);
        sv.setLayoutDirection(Ui.dirOf(a));
        sv.addView(root);

        root.addView(label(a, ui, a.getString(R.string.form_name)));
        final EditText title = new EditText(a);
        title.setText(d.title);
        title.setSingleLine(true);
        title.setGravity(Gravity.START);
        root.addView(title);

        root.addView(label(a, ui, a.getString(R.string.form_type)));
        final List<String> types = Store.allTypes(a, all);
        if (!types.contains(d.type) && d.type.length() > 0) types.add(d.type);
        types.add(NEW_TYPE);
        final Spinner typeSp = new Spinner(a);
        typeSp.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, iconLabels(a, types, NEW_TYPE)));
        typeSp.setSelection(Math.max(0, types.indexOf(d.type)));
        root.addView(typeSp);
        final EditText typeNew = new EditText(a);
        typeNew.setHint(a.getString(R.string.form_new_type_hint));
        typeNew.setSingleLine(true);
        typeNew.setVisibility(View.GONE);
        root.addView(typeNew);
        typeSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                typeNew.setVisibility(types.get(pos).equals(NEW_TYPE) ? View.VISIBLE : View.GONE);
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });

        root.addView(label(a, ui, a.getString(R.string.form_owner)));
        final List<String> owners = new ArrayList<>();
        for (Store.Doc x : all) if (x.owner.length() > 0 && !owners.contains(x.owner)) owners.add(x.owner);
        if (d.owner.length() > 0 && !owners.contains(d.owner)) owners.add(d.owner);
        Collections.sort(owners);
        owners.add(NEW_OWNER);
        final Spinner ownerSp = new Spinner(a);
        ownerSp.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, owners));
        final EditText ownerNew = new EditText(a);
        ownerNew.setHint(a.getString(R.string.form_owner_hint));
        ownerNew.setSingleLine(true);
        root.addView(ownerSp);
        root.addView(ownerNew);
        boolean noOwners = owners.size() == 1;
        if (d.owner.length() > 0) ownerSp.setSelection(owners.indexOf(d.owner));
        else ownerSp.setSelection(owners.size() - 1);
        ownerNew.setVisibility(noOwners || d.owner.length() == 0 ? View.VISIBLE : View.GONE);
        ownerSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                ownerNew.setVisibility(owners.get(pos).equals(NEW_OWNER) ? View.VISIBLE : View.GONE);
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });

        root.addView(label(a, ui, a.getString(R.string.form_expiry)));
        final String[] exp = {d.expiry == null ? "" : d.expiry};
        final Button expBtn = new Button(a);
        final Runnable upd = new Runnable() { public void run() {
            expBtn.setText(exp[0].isEmpty() ? a.getString(R.string.form_no_date) : exp[0] + "  " + a.getString(R.string.form_tap_change));
        } };
        upd.run();
        expBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            LocalDate base = LocalDate.now().plusYears(1);
            try { if (!exp[0].isEmpty()) base = LocalDate.parse(exp[0]); } catch (Exception e) { }
            new DatePickerDialog(a, new DatePickerDialog.OnDateSetListener() {
                public void onDateSet(DatePicker p, int y, int m, int day) {
                    exp[0] = LocalDate.of(y, m + 1, day).toString();
                    upd.run();
                }
            }, base.getYear(), base.getMonthValue() - 1, base.getDayOfMonth()).show();
        } });
        root.addView(expBtn);
        TextView clear = ui.tv(a.getString(R.string.form_clear_date), 13, ui.primary, true);
        clear.setPadding(0, ui.dp(8), 0, ui.dp(8));
        clear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { exp[0] = ""; upd.run(); } });
        root.addView(clear);

        replaceNote = null;
        if (!isNew && replace != null) {
            root.addView(label(a, ui, a.getString(R.string.form_file)));
            TextView rb = ui.button(a.getString(R.string.form_replace), false, new View.OnClickListener() { public void onClick(View v) { replace.pick(); } });
            root.addView(rb, ui.lpm(-1, -2, 0, 6, 0, 0));
            replaceNote = ui.tv("", 13, ui.sub, false);
            replaceNote.setPadding(0, ui.dp(8), 0, ui.dp(8));
            replaceNote.setVisibility(View.GONE);
            root.addView(replaceNote);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(isNew ? a.getString(R.string.form_new) : a.getString(R.string.form_edit))
                .setView(sv)
                .setCancelable(false)
                .setPositiveButton(a.getString(R.string.save), null)
                .setNegativeButton(a.getString(R.string.cancel), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface di, int w) { done.onCancel(); }
                });
        if (!isNew) b.setNeutralButton(a.getString(R.string.delete), null);
        final AlertDialog dlg = b.create();
        dlg.show();
        ui.styleDialog(dlg);
        // the host updates this note while the form is open; drop the view reference when it closes
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface di) { replaceNote = null; }
        });
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String t = title.getText().toString().trim();
            String ty = types.get(typeSp.getSelectedItemPosition());
            if (ty.equals(NEW_TYPE)) ty = typeNew.getText().toString().trim();
            String ow = owners.get(ownerSp.getSelectedItemPosition());
            if (ow.equals(NEW_OWNER)) ow = ownerNew.getText().toString().trim();
            if (t.isEmpty()) { Toast.makeText(a, a.getString(R.string.enter_name), Toast.LENGTH_SHORT).show(); return; }
            if (ty.isEmpty()) { Toast.makeText(a, a.getString(R.string.enter_type), Toast.LENGTH_SHORT).show(); return; }
            if (ow.isEmpty()) { Toast.makeText(a, a.getString(R.string.enter_owner), Toast.LENGTH_SHORT).show(); return; }
            d.title = t; d.type = ty; d.owner = ow; d.expiry = exp[0];
            dlg.dismiss();
            done.onSave();
        } });
        if (!isNew) dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            new AlertDialog.Builder(a).setMessage(a.getString(R.string.delete_confirm))
                .setPositiveButton(a.getString(R.string.delete), new DialogInterface.OnClickListener() { public void onClick(DialogInterface x, int w) {
                    dlg.dismiss(); done.onDelete(); } })
                .setNegativeButton(a.getString(R.string.cancel), null).show();
        } });
    }

    static List<String> iconLabels(Activity a, List<String> types, String newTypeLabel) {
        List<String> l = new ArrayList<>();
        for (String t : types) l.add(t.equals(newTypeLabel) ? t : Store.icon(a, t) + "  " + L.typeName(a, t));
        return l;
    }

    static TextView label(Activity a, Ui ui, String s) {
        TextView t = ui.tv(s, 13, ui.sub, true);
        t.setPadding(0, ui.dp(14), 0, ui.dp(2));
        return t;
    }
}
