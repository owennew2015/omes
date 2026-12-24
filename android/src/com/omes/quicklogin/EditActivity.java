package com.omes.quicklogin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import java.util.UUID;

/** Adds, changes or deletes one account. */
public class EditActivity extends Activity {
    private AccountList accounts;
    private Account editing;
    private EditText name, studentId, password, acadPassword;
    private CheckBox different;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Keeps passwords out of screenshots and the recent-apps preview.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.edit);
        name = (EditText) findViewById(R.id.name);
        studentId = (EditText) findViewById(R.id.student_id);
        password = (EditText) findViewById(R.id.password);
        acadPassword = (EditText) findViewById(R.id.acad_password);
        different = (CheckBox) findViewById(R.id.different);

        try {
            accounts = Vault.load(this);
        } catch (Exception e) {
            accounts = new AccountList(); // the list screen has already said the old ones can't be opened
        }
        String id = getIntent().getStringExtra("id");
        editing = id == null ? null : accounts.get(id);

        different.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                findViewById(R.id.other).setVisibility(on ? View.VISIBLE : View.GONE);
            }
        });
        ((CheckBox) findViewById(R.id.show)).setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                password.setTransformationMethod(on ? null : PasswordTransformationMethod.getInstance());
                acadPassword.setTransformationMethod(on ? null : PasswordTransformationMethod.getInstance());
            }
        });
        findViewById(R.id.save).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { save(); }
        });

        if (editing != null) {
            ((TextView) findViewById(R.id.title)).setText(R.string.edit_account);
            if (state == null) {
                name.setText(editing.name);
                studentId.setText(editing.studentId);
                password.setText(editing.password);
                acadPassword.setText(editing.otherPassword);
                different.setChecked(!editing.otherPassword.isEmpty());
            }
            View delete = findViewById(R.id.delete);
            delete.setVisibility(View.VISIBLE);
            delete.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDelete(); }
            });
        }
    }

    private void save() {
        String other = different.isChecked() ? acadPassword.getText().toString() : "";
        boolean complete = (!different.isChecked() || filled(acadPassword)) & filled(password) & filled(studentId) & filled(name);
        if (!complete) return;
        accounts.put(new Account(editing == null ? UUID.randomUUID().toString() : editing.id,
                name.getText().toString().trim(), studentId.getText().toString().trim(), password.getText().toString(), other));
        store();
    }

    private boolean filled(EditText field) {
        boolean ok = !field.getText().toString().trim().isEmpty();
        if (!ok) {
            field.setError(getString(R.string.required));
            field.requestFocus();
        }
        return ok;
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.delete_title, editing.name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_yes, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        accounts.remove(editing.id);
                        store();
                    }
                }).show();
    }

    private void store() {
        try {
            Vault.save(this, accounts);
            LoginActivity.rememberJoined(this, null); // the login may have changed, so join again next time
            finish();
        } catch (Exception e) {
            Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show();
        }
    }
}
