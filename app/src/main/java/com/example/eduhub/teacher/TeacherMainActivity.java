package com.example.eduhub.teacher;

import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.example.eduhub.R;
import com.example.eduhub.network.session.UserSessionManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class TeacherMainActivity extends AppCompatActivity {

    private String teacherId;
    private BottomNavigationView bottomNavigationView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_teacher_main);

        
        teacherId = UserSessionManager.getInstance(this).getTeacherId();
        if (teacherId == null || teacherId.isEmpty()) {
            
            teacherId = getIntent().getStringExtra("teacherId");
        }
        if (teacherId == null || teacherId.isEmpty()) {
            teacherId = getIntent().getStringExtra("userId");
        }

        bottomNavigationView = findViewById(R.id.bottomNavigationView);

        bottomNavigationView.setOnItemSelectedListener(menuItem -> {
            switch (menuItem.getItemId()) {
                case R.id.scheduleFragmentB:
                    replaceFragment(createFragmentWithTeacherId(new TeacherScheduleFragment()));
                    break;
                case R.id.marksFragmentB:
                    replaceFragment(createFragmentWithTeacherId(new TeacherJournalSelectorFragment()));
                    break;
                case R.id.tasks_menu:
                    replaceFragment(createFragmentWithTeacherId(new TeacherTasksFragment()));
                    break;
                case R.id.profile_menu:
                    replaceFragment(createFragmentWithTeacherId(new TeacherProfileFragment()));
                    break;
            }
            return true;
        });

        getSupportFragmentManager().addOnBackStackChangedListener(this::updateBottomNavVisibility);

        if (savedInstanceState == null) {
            replaceFragment(createFragmentWithTeacherId(new TeacherProfileFragment()));
            bottomNavigationView.setSelectedItemId(R.id.profile_menu);
        } else {
            updateBottomNavVisibility();
        }
    }

    private void updateBottomNavVisibility() {
        if (bottomNavigationView == null) {
            return;
        }
        boolean overlay = getSupportFragmentManager().getBackStackEntryCount() > 0;
        bottomNavigationView.setVisibility(overlay ? View.GONE : View.VISIBLE);
    }

    private Fragment createFragmentWithTeacherId(Fragment fragment) {
        Bundle args = new Bundle();
        args.putString("teacherId", teacherId);
        fragment.setArguments(args);
        return fragment;
    }

    private void replaceFragment(Fragment fragment) {
        FragmentManager fragmentManager = getSupportFragmentManager();
        FragmentTransaction fragmentTransaction = fragmentManager.beginTransaction();
        fragmentTransaction.replace(R.id.fragmentContainerView, fragment);
        fragmentTransaction.commit();
    }
}
