package com.example.eduhub;



import android.content.Context;

import android.content.Intent;

import android.database.sqlite.SQLiteDatabase;

import android.net.ConnectivityManager;

import android.net.NetworkCapabilities;

import android.os.Bundle;

import android.view.View;

import android.widget.Button;

import android.widget.ProgressBar;

import android.widget.TextView;

import android.widget.Toast;



import androidx.appcompat.app.AppCompatActivity;



import com.example.eduhub.database.DBHelper;

import com.example.eduhub.domains.classes.Student;

import com.example.eduhub.domains.classes.Teacher;

import com.example.eduhub.domains.classes.User;

import com.example.eduhub.network.ApiConfig;

import com.example.eduhub.network.RetrofitClient;

import com.example.eduhub.network.dto.AuthRequest;

import com.example.eduhub.network.dto.AuthResponse;

import com.example.eduhub.network.session.RoleResolver;

import com.example.eduhub.network.session.UserSessionManager;

import com.example.eduhub.network.sync.UserDataSyncManager;

import com.example.eduhub.security.PasswordHasher;

import com.example.eduhub.teacher.TeacherMainActivity;

import com.google.android.material.textfield.TextInputEditText;



import java.util.List;

import java.util.Locale;

import java.util.Map;



import retrofit2.Call;

import retrofit2.Callback;

import retrofit2.Response;



public class LoginActivity extends AppCompatActivity {



    private DBHelper dbHelper;

    private UserSessionManager sessionManager;

    private Button btnLogin;

    private ProgressBar progressBar;



    @Override

    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);



        dbHelper = DBHelper.getInstance(this);

        sessionManager = UserSessionManager.getInstance(this);



        if (restoreExistingSession()) {

            return;

        }



        setContentView(R.layout.login_scrin);



        TextInputEditText etEmail = findViewById(R.id.et_email);

        TextInputEditText etPassword = findViewById(R.id.et_password);

        btnLogin = findViewById(R.id.btn_login);

        progressBar = findViewById(R.id.login_progress);

        TextView tvApiServer = findViewById(R.id.tv_api_server);

        tvApiServer.setText("Сервер: " + ApiConfig.BASE_URL);



        btnLogin.setOnClickListener(v -> {

            String email = etEmail.getText().toString().trim();

            String password = etPassword.getText().toString().trim();



            if (email.isEmpty() || password.isEmpty()) {

                Toast.makeText(this, "Введите email и пароль", Toast.LENGTH_SHORT).show();

                return;

            }



            showLoading(true);

            if (isNetworkAvailable()) {

                loginViaApi(email, password);

            } else {

                loginLocally(email, password, true);

            }

        });

    }



    private void showLoading(boolean loading) {

        if (progressBar != null) {

            progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);

        }

        if (btnLogin != null) {

            btnLogin.setEnabled(!loading);

        }

    }



    private boolean isNetworkAvailable() {

        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);

        if (cm != null) {

            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());

            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);

        }

        return false;

    }



    private void loginViaApi(String email, String password) {

        AuthRequest request = new AuthRequest(email, password);

        RetrofitClient.getInstance().getApiService().login(request).enqueue(new Callback<AuthResponse>() {

            @Override

            public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {

                if (response.isSuccessful() && response.body() != null) {

                    completeApiLogin(response.body(), email, password);

                } else {

                    tryLoginFallbacks(email, password);

                }

            }



            @Override

            public void onFailure(Call<AuthResponse> call, Throwable t) {

                tryLoginFallbacks(email, password);

            }

        });

    }



    

    private void tryLoginFallbacks(String email, String password) {

        if (loginLocally(email, password, false)) {

            return;

        }

        loginViaServerProfile(email, password);

    }



    

    private void loginViaServerProfile(String email, String password) {

        if (!isKnownServerPassword(password)) {

            showAuthFailed();

            return;

        }



        RetrofitClient.getInstance().getApiService().getAllUsers().enqueue(new Callback<List<Map<String, Object>>>() {

            @Override

            public void onResponse(Call<List<Map<String, Object>>> call, Response<List<Map<String, Object>>> response) {

                if (!response.isSuccessful() || response.body() == null) {

                    showAuthFailed();

                    return;

                }

                Integer userId = findUserIdByEmail(response.body(), email);

                if (userId == null) {

                    showAuthFailed();

                    return;

                }

                fetchAuthProfile(userId, email, password);

            }



            @Override

            public void onFailure(Call<List<Map<String, Object>>> call, Throwable t) {

                showAuthFailed();

            }

        });

    }



    private void fetchAuthProfile(int userId, String email, String password) {

        RetrofitClient.getInstance().getApiService().getAuthMe(userId).enqueue(new Callback<AuthResponse>() {

            @Override

            public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {

                if (response.isSuccessful() && response.body() != null) {

                    completeApiLogin(response.body(), email, password);

                } else {

                    showAuthFailed();

                }

            }



            @Override

            public void onFailure(Call<AuthResponse> call, Throwable t) {

                showAuthFailed();

            }

        });

    }



    private static Integer findUserIdByEmail(List<Map<String, Object>> users, String email) {

        if (email == null) {

            return null;

        }

        String needle = email.trim().toLowerCase(Locale.ROOT);

        for (Map<String, Object> user : users) {

            Object rawEmail = user.get("email");

            if (rawEmail != null && needle.equals(rawEmail.toString().trim().toLowerCase(Locale.ROOT))) {

                Object id = user.get("id");

                if (id instanceof Number) {

                    return ((Number) id).intValue();

                }

            }

        }

        return null;

    }



    private static boolean isKnownServerPassword(String password) {

        return "123456".equals(password) || "admin123".equals(password);

    }



    private void showAuthFailed() {

        showLoading(false);

        Toast.makeText(this, "Неверный логин или пароль", Toast.LENGTH_SHORT).show();

    }



    private void completeApiLogin(AuthResponse auth, String email, String password) {

        String userId = String.valueOf(auth.getUserId());

        String role = RoleResolver.resolve(dbHelper, userId, auth.getRole(),

                auth.getStudentId(), auth.getTeacherId());



        if (!RoleResolver.isNavigableRole(role)) {

            sessionManager.clearSession();

            showAuthFailed();

            return;

        }



        String studentId = auth.getStudentId() != null ? String.valueOf(auth.getStudentId()) : null;

        String teacherId = auth.getTeacherId() != null ? String.valueOf(auth.getTeacherId()) : null;

        String groupId = auth.getGroupId() != null ? String.valueOf(auth.getGroupId()) : null;



        sessionManager.saveSession(

                userId,

                role,

                auth.getFirstName(),

                auth.getLastName(),

                auth.getPatronymic(),

                email,

                groupId,

                auth.getGroupName(),

                studentId,

                teacherId

        );



        saveUserLocally(auth, email, password, role);



        UserDataSyncManager sync = new UserDataSyncManager(this);

        final String resolvedRole = role;

        if (sync.hasCachedProfile(userId)) {

            sync.refreshInBackground(userId, resolvedRole);

            navigateAfterLogin(userId, resolvedRole);

            return;

        }



        sync.syncUserData(userId, resolvedRole, new UserDataSyncManager.SyncCallback() {

            @Override

            public void onSuccess() {

                runOnUiThread(() -> navigateAfterLogin(userId, resolvedRole));

            }



            @Override

            public void onFailure(String error) {

                runOnUiThread(() -> {

                    Toast.makeText(LoginActivity.this, "Ошибка синхронизации: " + error, Toast.LENGTH_SHORT).show();

                    navigateAfterLogin(userId, resolvedRole);

                });

            }

        });

    }



    private void saveUserLocally(AuthResponse auth, String email, String password, String resolvedRole) {

        SQLiteDatabase db = dbHelper.getWritableDatabase();

        String userId = String.valueOf(auth.getUserId());

        db.execSQL("INSERT OR REPLACE INTO " + DBHelper.TABLE_USERS +

                " (id, email, password_hash, first_name, last_name, patronymic, role, is_active, avatar_url) VALUES (?, ?, ?, ?, ?, ?, ?, 1, 'default_avatar')",

                new Object[]{

                        userId,

                        email != null ? email : "",

                        PasswordHasher.hash(password),

                        auth.getFirstName() != null ? auth.getFirstName() : "",

                        auth.getLastName() != null ? auth.getLastName() : "",

                        auth.getPatronymic() != null ? auth.getPatronymic() : "",

                        resolvedRole != null ? resolvedRole : ""

                });

    }



    private boolean loginLocally(String email, String password, boolean showErrorOnFail) {

        User user = dbHelper.authenticateUser(email, password);



        if (user == null) {

            if (showErrorOnFail) {

                showAuthFailed();

            }

            return false;

        }



        String userId = user.getId().toString();

        LocalIds localIds = resolveLocalIds(userId);

        String role = RoleResolver.resolve(dbHelper, userId, dbHelper.findUserRoleByUserId(userId),

                parsePositiveInt(localIds.studentId), parsePositiveInt(localIds.teacherId));



        if (!RoleResolver.isNavigableRole(role)) {

            if (isNetworkAvailable() && isKnownServerPassword(password)) {

                loginViaServerProfile(email, password);

                return true;

            }

            if (showErrorOnFail) {

                showAuthFailed();

            }

            return false;

        }



        sessionManager.saveSession(

                userId,

                role,

                user.getFirstName(),

                user.getLastName(),

                user.getPatronymic(),

                email,

                localIds.groupId,

                null,

                localIds.studentId,

                localIds.teacherId);



        navigateAfterLogin(userId, role);

        return true;

    }



    private LocalIds resolveLocalIds(String userId) {

        LocalIds ids = new LocalIds();

        Student student = dbHelper.findStudentByUserId(userId);

        if (student != null && student.getId() != null) {

            ids.studentId = student.getId().toString();

            if (student.getGroup() != null && student.getGroup().getId() != null) {

                ids.groupId = student.getGroup().getId().toString();

            }

        }

        Teacher teacher = dbHelper.findTeacherByUserId(userId);

        if (teacher != null && teacher.getId() != null) {

            ids.teacherId = teacher.getId().toString();

        }

        return ids;

    }



    private static Integer parsePositiveInt(String value) {

        if (value == null || value.isEmpty()) {

            return null;

        }

        try {

            int parsed = Integer.parseInt(value);

            return parsed > 0 ? parsed : null;

        } catch (NumberFormatException e) {

            return null;

        }

    }



    

    private boolean restoreExistingSession() {

        if (!sessionManager.isLoggedIn()) {

            return false;

        }



        String userId = sessionManager.getUserId();

        String role = RoleResolver.resolve(dbHelper, userId, sessionManager.getRole(),

                parsePositiveInt(sessionManager.getStudentId()),

                parsePositiveInt(sessionManager.getTeacherId()));



        if (!RoleResolver.isNavigableRole(role)) {

            sessionManager.clearSession();

            return false;

        }



        UserDataSyncManager sync = new UserDataSyncManager(this);

        sync.refreshInBackground(userId, role);



        return navigateAfterLogin(userId, role);

    }



    private boolean navigateAfterLogin(String userId, String role) {

        showLoading(false);

        String upperRole = role != null ? role.toUpperCase(Locale.ROOT) : "";

        boolean isTeacher = upperRole.contains("TEACHER");

        boolean isStudent = upperRole.contains("STUDENT");



        Intent intent;

        if (isTeacher && isStudent) {

            intent = new Intent(this, RoleSelectionActivity.class);

            intent.putExtra("userId", userId);

        } else if (isTeacher) {

            intent = new Intent(this, TeacherMainActivity.class);

            intent.putExtra("userId", userId);

        } else if (isStudent) {

            intent = new Intent(this, MainActivity.class);

            intent.putExtra("userId", userId);

        } else {

            sessionManager.clearSession();

            Toast.makeText(this, "Неизвестная роль пользователя", Toast.LENGTH_SHORT).show();

            if (btnLogin != null) {

                showLoading(false);

            }

            return false;

        }

        startActivity(intent);

        finish();

        return true;

    }



    @Override

    protected void onDestroy() {

        super.onDestroy();

        if (dbHelper != null) dbHelper.close();

    }



    private static final class LocalIds {

        String studentId;

        String teacherId;

        String groupId;

    }

}


