package com.example.eduhub;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.example.eduhub.database.DBHelper;
import com.example.eduhub.databinding.ActivityMainBinding;
import com.example.eduhub.marks.MarksFragment;
import com.example.eduhub.schedule.fragments.ScheduleFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;

public class MainActivity extends AppCompatActivity {

    ActivityMainBinding binding;
    private String studentId;
    private String userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        userId = getIntent().getStringExtra("userId");
        studentId = resolveStudentId(userId);
        if (studentId == null || studentId.isEmpty()) {
            String sessionStudentId = com.example.eduhub.network.session.UserSessionManager
                    .getInstance(this).getStudentId();
            if (sessionStudentId != null) studentId = sessionStudentId;
        }

        binding.bottomNavigationView.setOnItemSelectedListener(menuItem -> {

            switch (menuItem.getItemId()){
                case R.id.scheduleFragmentB:
                    replaceFragment(createFragmentWithStudentId(new ScheduleFragment()));
                    break;
                case R.id.marksFragmentB:
                    replaceFragment(createFragmentWithStudentId(new MarksFragment()));
                    break;
                case R.id.tasks_menu:
                    replaceFragment(createFragmentWithStudentId(new com.example.eduhub.tasks.TasksFragment()));
                    break;
                case R.id.school_menu:
                    replaceFragment(createFragmentWithStudentId(new com.example.eduhub.school.SchoolFragment()));
                    break;
            }

            return true;
        });

        getSupportFragmentManager().addOnBackStackChangedListener(this::updateBottomNavVisibility);

        if (savedInstanceState == null) {
            binding.bottomNavigationView.setSelectedItemId(R.id.scheduleFragmentB);
        } else {
            updateBottomNavVisibility();
        }

    }

    private void updateBottomNavVisibility() {
        if (binding == null || binding.bottomNavigationView == null) {
            return;
        }
        boolean overlay = getSupportFragmentManager().getBackStackEntryCount() > 0;
        binding.bottomNavigationView.setVisibility(overlay ? View.GONE : View.VISIBLE);
    }

    private String resolveStudentId(String userId) {
        if (userId == null) return "";
        DBHelper dbHelper = DBHelper.getInstance(this);
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT id FROM students WHERE user_id = ?", new String[]{userId});
        String sid = "";
        if (c.moveToFirst()) {
            sid = c.getString(0);
        }
        c.close();
        db.close();
        dbHelper.close();
        return sid;
    }

    private Fragment createFragmentWithStudentId(Fragment fragment) {
        Bundle args = new Bundle();
        args.putString("studentId", studentId);
        args.putString("userId", userId);
        fragment.setArguments(args);
        return fragment;
    }

    private void replaceFragment(Fragment fragment){
        FragmentManager fragmentManager = getSupportFragmentManager();
        FragmentTransaction fragmentTransaction = fragmentManager.beginTransaction();
        fragmentTransaction.replace(R.id.fragmentContainerView, fragment);
        fragmentTransaction.commit();

    }

}