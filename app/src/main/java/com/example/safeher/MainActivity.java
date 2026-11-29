package com.example.safeher;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.example.safeher.activities.LoginActivity;
import com.example.safeher.fragments.HomeFragment;
import com.example.safeher.fragments.JourneyFragment;
import com.example.safeher.fragments.ProfileFragment;
import com.example.safeher.fragments.SafetyFragment;
import com.example.safeher.repositories.AuthRepository;
import com.example.safeher.utils.UiFactory;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.navigation.NavigationBarView;

/**
 * Main SafeHer container activity preserving activity_main.xml,
 * constructing the 4-section BottomNavigationView programmatically in Java,
 * and enforcing Firebase Authentication session state.
 */
public class MainActivity extends AppCompatActivity {

    public static final int NAV_HOME = 1001;
    public static final int NAV_JOURNEY = 1002;
    public static final int NAV_SAFETY = 1003;
    public static final int NAV_PROFILE = 1004;

    private BottomNavigationView bottomNavigation;
    private int fragmentContainerId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AuthRepository authRepository = AuthRepository.getInstance(this);
        if (!authRepository.isUserLoggedIn()) {
            redirectToLogin();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ConstraintLayout mainLayout = findViewById(R.id.main);
        mainLayout.setBackgroundColor(UiFactory.COLOR_BACKGROUND);
        mainLayout.removeAllViews();

        ViewCompat.setOnApplyWindowInsetsListener(mainLayout, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });

        buildNavigationShell(mainLayout);

        if (savedInstanceState == null) {
            bottomNavigation.setSelectedItemId(NAV_HOME);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!AuthRepository.getInstance(this).isUserLoggedIn()) {
            redirectToLogin();
        }
    }

    private void buildNavigationShell(ConstraintLayout mainLayout) {
        MaterialCardView banner = UiFactory.createFirebaseBanner(this);
        int bannerId = View.generateViewId();
        banner.setId(bannerId);
        ConstraintLayout.LayoutParams bannerParams = new ConstraintLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT);
        int hMargin = UiFactory.dp(this, 16);
        bannerParams.setMargins(hMargin, UiFactory.dp(this, 10), hMargin, 0);
        mainLayout.addView(banner, bannerParams);

        FrameLayout fragmentContainer = new FrameLayout(this);
        fragmentContainerId = View.generateViewId();
        fragmentContainer.setId(fragmentContainerId);
        mainLayout.addView(fragmentContainer, new ConstraintLayout.LayoutParams(0, 0));

        bottomNavigation = new BottomNavigationView(this);
        int bottomNavId = View.generateViewId();
        bottomNavigation.setId(bottomNavId);
        bottomNavigation.setBackgroundColor(UiFactory.COLOR_SURFACE);
        bottomNavigation.setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);

        Menu menu = bottomNavigation.getMenu();
        menu.add(Menu.NONE, NAV_HOME, 0, "Home").setIcon(R.drawable.ic_home);
        menu.add(Menu.NONE, NAV_JOURNEY, 1, "Journey").setIcon(R.drawable.ic_journey);
        menu.add(Menu.NONE, NAV_SAFETY, 2, "Safety").setIcon(R.drawable.ic_shield);
        menu.add(Menu.NONE, NAV_PROFILE, 3, "Profile").setIcon(R.drawable.ic_person);

        bottomNavigation.setOnItemSelectedListener(item -> {
            Fragment selected = createFragmentForMenuId(item.getItemId());
            if (selected != null) {
                loadFragment(selected);
                return true;
            }
            return false;
        });
        mainLayout.addView(bottomNavigation, new ConstraintLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT));

        ConstraintSet set = new ConstraintSet();
        set.clone(mainLayout);

        set.connect(bannerId, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP);
        set.connect(bannerId, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START);
        set.connect(bannerId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END);

        set.connect(fragmentContainerId, ConstraintSet.TOP, bannerId, ConstraintSet.BOTTOM);
        set.connect(fragmentContainerId, ConstraintSet.BOTTOM, bottomNavId, ConstraintSet.TOP);
        set.connect(fragmentContainerId, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START);
        set.connect(fragmentContainerId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END);

        set.connect(bottomNavId, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM);
        set.connect(bottomNavId, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START);
        set.connect(bottomNavId, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END);

        set.applyTo(mainLayout);
    }

    public void navigateToTab(int menuItemId) {
        if (bottomNavigation != null) {
            bottomNavigation.setSelectedItemId(menuItemId);
        }
    }

    private Fragment createFragmentForMenuId(int itemId) {
        if (itemId == NAV_HOME) {
            return new HomeFragment();
        } else if (itemId == NAV_JOURNEY) {
            return new JourneyFragment();
        } else if (itemId == NAV_SAFETY) {
            return new SafetyFragment();
        } else if (itemId == NAV_PROFILE) {
            return new ProfileFragment();
        }
        return null;
    }

    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(fragmentContainerId, fragment)
                .commit();
    }

    private void redirectToLogin() {
        Intent intent = new Intent(MainActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
