package com.example.safeher.activities;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.R;
import com.example.safeher.adapters.EmergencyContactAdapter;
import com.example.safeher.models.EmergencyContact;
import com.example.safeher.repositories.AuthRepository;
import com.example.safeher.repositories.EmergencyContactRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.utils.UiFactory;
import com.example.safeher.utils.UiUtils;
import com.example.safeher.utils.ValidationUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

/**
 * Programmatic Java Activity for managing trusted emergency contacts (Add, View, Edit, Delete)
 * stored in Firebase Cloud Firestore under users/{uid}/emergency_contacts.
 */
public class EmergencyContactsActivity extends AppCompatActivity
        implements EmergencyContactAdapter.OnContactActionListener {

    private ListView lvContacts;
    private LinearLayout layoutEmptyState;
    private ProgressBar progressBar;
    private ExtendedFloatingActionButton fabAddContact;

    private EmergencyContactAdapter adapter;
    private EmergencyContactRepository contactRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AuthRepository authRepository = AuthRepository.getInstance(this);
        if (!authRepository.isUserLoggedIn()) {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }

        contactRepository = EmergencyContactRepository.getInstance(this);

        FrameLayout root = buildUi();
        setContentView(root);
        UiUtils.setupEdgeToEdge(this, root);

        loadContacts();
    }

    private FrameLayout buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(UiFactory.COLOR_BACKGROUND);

        LinearLayout mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("Emergency Contacts");
        toolbar.setTitleTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        toolbar.setBackgroundColor(UiFactory.COLOR_SURFACE);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        mainColumn.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialCardView banner = UiFactory.createFirebaseBanner(this);
        LinearLayout.LayoutParams bannerParams = UiFactory.matchWrapParams(this, 10);
        int hMargin = UiFactory.dp(this, 16);
        bannerParams.setMargins(hMargin, UiFactory.dp(this, 10), hMargin, 0);
        mainColumn.addView(banner, bannerParams);

        TextView subtitle = UiFactory.createSubtitle(this,
                "Trusted people who will receive your SOS alerts");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setPadding(UiFactory.dp(this, 20), UiFactory.dp(this, 12),
                UiFactory.dp(this, 20), UiFactory.dp(this, 6));
        mainColumn.addView(subtitle);

        FrameLayout contentArea = new FrameLayout(this);

        lvContacts = new ListView(this);
        lvContacts.setDivider(null);
        lvContacts.setDividerHeight(0);
        lvContacts.setClipToPadding(false);
        lvContacts.setPadding(hMargin, UiFactory.dp(this, 8), hMargin, UiFactory.dp(this, 88));
        adapter = new EmergencyContactAdapter(this);
        lvContacts.setAdapter(adapter);
        contentArea.addView(lvContacts, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        layoutEmptyState = new LinearLayout(this);
        layoutEmptyState.setOrientation(LinearLayout.VERTICAL);
        layoutEmptyState.setGravity(Gravity.CENTER);
        int emptyPad = UiFactory.dp(this, 32);
        layoutEmptyState.setPadding(emptyPad, emptyPad, emptyPad, emptyPad);
        layoutEmptyState.setVisibility(View.GONE);

        ImageView emptyIcon = new ImageView(this);
        emptyIcon.setImageResource(R.drawable.ic_contacts);
        emptyIcon.setImageTintList(ColorStateList.valueOf(UiFactory.COLOR_PRIMARY));
        int iconSize = UiFactory.dp(this, 64);
        layoutEmptyState.addView(emptyIcon, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView emptyTitle = new TextView(this);
        emptyTitle.setText("No Emergency Contacts Yet");
        emptyTitle.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        emptyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        emptyTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams etParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etParams.topMargin = UiFactory.dp(this, 14);
        layoutEmptyState.addView(emptyTitle, etParams);

        TextView emptyDesc = UiFactory.createSubtitle(this,
                "Tap Add Contact to save trusted family members or friends for emergency alerts.");
        emptyDesc.setGravity(Gravity.CENTER);
        layoutEmptyState.addView(emptyDesc, UiFactory.matchWrapParams(this, 6));

        FrameLayout.LayoutParams emptyParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        emptyParams.gravity = Gravity.CENTER;
        contentArea.addView(layoutEmptyState, emptyParams);

        progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        FrameLayout.LayoutParams pbParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbParams.gravity = Gravity.CENTER;
        contentArea.addView(progressBar, pbParams);

        mainColumn.addView(contentArea, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(mainColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        fabAddContact = new ExtendedFloatingActionButton(this);
        fabAddContact.setText("Add Contact");
        fabAddContact.setTextColor(Color.WHITE);
        fabAddContact.setIconResource(R.drawable.ic_add);
        fabAddContact.setIconTint(ColorStateList.valueOf(Color.WHITE));
        fabAddContact.setBackgroundTintList(ColorStateList.valueOf(UiFactory.COLOR_PRIMARY));
        fabAddContact.setOnClickListener(v -> showContactDialog(null));

        FrameLayout.LayoutParams fabParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fabParams.gravity = Gravity.BOTTOM | Gravity.END;
        int fabMargin = UiFactory.dp(this, 20);
        fabParams.setMargins(fabMargin, fabMargin, fabMargin, fabMargin);
        root.addView(fabAddContact, fabParams);

        return root;
    }

    private void loadContacts() {
        setLoading(true);
        contactRepository.getCurrentUserEmergencyContacts(new RepositoryCallback<List<EmergencyContact>>() {
            @Override
            public void onSuccess(List<EmergencyContact> contacts) {
                setLoading(false);
                adapter.submitList(contacts);
                boolean isEmpty = contacts == null || contacts.isEmpty();
                layoutEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                lvContacts.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onError(String errorMessage) {
                setLoading(false);
                layoutEmptyState.setVisibility(View.VISIBLE);
                lvContacts.setVisibility(View.GONE);
                Toast.makeText(EmergencyContactsActivity.this, errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showContactDialog(@Nullable EmergencyContact existingContact) {
        boolean isEdit = existingContact != null;

        LinearLayout dialogContainer = UiFactory.createVerticalContainer(this, 20);
        TextInputLayout tilName = UiFactory.createTextInput(
                this, "Contact Name",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                        | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                false);
        TextInputLayout tilPhone = UiFactory.createTextInput(
                this, "Contact Phone Number",
                InputType.TYPE_CLASS_PHONE,
                false);

        dialogContainer.addView(tilName, UiFactory.matchWrapParams(this, 0));
        dialogContainer.addView(tilPhone, UiFactory.matchWrapParams(this, 12));

        if (isEdit) {
            UiFactory.setInputText(tilName, existingContact.getName());
            UiFactory.setInputText(tilPhone, existingContact.getPhoneNumber());
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(isEdit ? "Edit Emergency Contact" : "Add Emergency Contact")
                .setView(dialogContainer)
                .setPositiveButton(isEdit ? "Save" : "Add", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            tilName.setError(null);
            tilPhone.setError(null);

            String name = UiFactory.readInput(tilName);
            String phone = UiFactory.readInput(tilPhone);

            String nameError = ValidationUtils.validateContactName(name);
            if (nameError != null) {
                tilName.setError(nameError);
                tilName.requestFocus();
                return;
            }

            String phoneError = ValidationUtils.validatePhoneNumber(phone);
            if (phoneError != null) {
                tilPhone.setError(phoneError);
                tilPhone.requestFocus();
                return;
            }

            dialog.dismiss();
            if (isEdit) {
                updateContact(existingContact, name, phone);
            } else {
                addContact(name, phone);
            }
        }));

        dialog.show();
    }

    private void addContact(String name, String phone) {
        setLoading(true);
        EmergencyContact contact = new EmergencyContact(name.trim(), phone);
        contactRepository.addEmergencyContactForCurrentUser(contact, new RepositoryCallback<EmergencyContact>() {
            @Override
            public void onSuccess(EmergencyContact result) {
                Toast.makeText(EmergencyContactsActivity.this,
                        "Emergency contact added", Toast.LENGTH_SHORT).show();
                loadContacts();
            }

            @Override
            public void onError(String errorMessage) {
                setLoading(false);
                Toast.makeText(EmergencyContactsActivity.this, errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void updateContact(EmergencyContact existingContact, String name, String phone) {
        setLoading(true);
        existingContact.setName(name.trim());
        existingContact.setPhoneNumber(phone);

        contactRepository.updateEmergencyContactForCurrentUser(existingContact,
                new RepositoryCallback<EmergencyContact>() {
                    @Override
                    public void onSuccess(EmergencyContact result) {
                        Toast.makeText(EmergencyContactsActivity.this,
                                "Emergency contact updated", Toast.LENGTH_SHORT).show();
                        loadContacts();
                    }

                    @Override
                    public void onError(String errorMessage) {
                        setLoading(false);
                        Toast.makeText(EmergencyContactsActivity.this, errorMessage, Toast.LENGTH_LONG).show();
                    }
                });
    }

    @Override
    public void onEditContact(EmergencyContact contact) {
        showContactDialog(contact);
    }

    @Override
    public void onDeleteContact(EmergencyContact contact) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Delete Contact")
                .setMessage("Remove " + contact.getName() + " from your emergency contacts?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    setLoading(true);
                    contactRepository.deleteEmergencyContactForCurrentUser(contact.getId(),
                            new RepositoryCallback<Void>() {
                                @Override
                                public void onSuccess(Void result) {
                                    Toast.makeText(EmergencyContactsActivity.this,
                                            "Emergency contact removed", Toast.LENGTH_SHORT).show();
                                    loadContacts();
                                }

                                @Override
                                public void onError(String errorMessage) {
                                    setLoading(false);
                                    Toast.makeText(EmergencyContactsActivity.this,
                                            errorMessage, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        fabAddContact.setEnabled(!loading);
    }
}
