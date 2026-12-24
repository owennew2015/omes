package com.omes.quicklogin;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import java.util.List;

/** The list of saved accounts. Tapping a name signs in. */
public class MainActivity extends Activity {
    private ListView list;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        list = (ListView) findViewById(R.id.list);
        findViewById(R.id.add).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, EditActivity.class)); }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        TextView intro = (TextView) findViewById(R.id.intro);
        AccountList accounts;
        try {
            accounts = Vault.load(this);
            intro.setText(accounts.all().isEmpty() ? R.string.empty : R.string.intro);
        } catch (Exception e) {
            accounts = new AccountList();
            intro.setText(R.string.unreadable);
        }
        list.setAdapter(new Rows(accounts.all()));
    }

    private void open(Class<?> screen, Account account) {
        startActivity(new Intent(this, screen).putExtra("id", account.id));
    }

    private final class Rows extends BaseAdapter {
        private final List<Account> accounts;

        Rows(List<Account> accounts) { this.accounts = accounts; }

        @Override public int getCount() { return accounts.size(); }
        @Override public Object getItem(int i) { return accounts.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View old, ViewGroup parent) {
            View row = old != null ? old : getLayoutInflater().inflate(R.layout.row, parent, false);
            final Account account = accounts.get(i);
            ((TextView) row.findViewById(R.id.name)).setText(account.name);
            ((TextView) row.findViewById(R.id.student_id)).setText(account.studentId);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(LoginActivity.class, account); }
            });
            View edit = row.findViewById(R.id.edit);
            edit.setContentDescription(getString(R.string.edit_for, account.name));
            edit.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(EditActivity.class, account); }
            });
            return row;
        }
    }
}
