package com.example.eduhub.database;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import androidx.annotation.Nullable;

import com.example.eduhub.domains.classes.Grade;
import com.example.eduhub.domains.classes.Attendance;
import com.example.eduhub.domains.classes.Assignment;
import com.example.eduhub.domains.classes.HomeworkCompletion;
import com.example.eduhub.domains.classes.Lesson;
import com.example.eduhub.domains.classes.Notification;
import com.example.eduhub.domains.classes.Announcement;
import com.example.eduhub.domains.classes.Student;
import com.example.eduhub.domains.classes.Teacher;
import com.example.eduhub.domains.classes.Subject;
import com.example.eduhub.domains.classes.StudentGroup;
import com.example.eduhub.domains.classes.User;
import com.example.eduhub.security.PasswordHasher;
import com.example.eduhub.network.sync.ServerSyncManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DBHelper extends SQLiteOpenHelper {

    
    
    private static final String DATABASE_NAME = "college_diary.db";
    private static final int DATABASE_VERSION = 21;
    private static final String APP_PREFERENCES = "diary_prefs";

    private static volatile DBHelper instance;

    private final Context context;
    private SharedPreferences sharedPreferences;

    
    public static DBHelper getInstance(Context context) {
        if (context == null) return null;
        if (instance == null) {
            synchronized (DBHelper.class) {
                if (instance == null) {
                    instance = new DBHelper(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    
    public static String normalizeGradeTypeForStorage(String raw) {
        if (raw == null || raw.isEmpty()) return "CURRENT";
        String t = raw.trim().toUpperCase();
        switch (t) {
            case "CURRENT":
            case "CONTROL":
            case "TEST":
            case "PRACTICAL":
            case "EXAM":
            case "CREDIT":
            case "HOMEWORK":
            case "ESSAY":
            case "TEST_PREP":
            case "LAB":
            case "ABSENT":
            case "EXEMPT":
            case "CREDIT_PASS":
                return t;
            case "REPORT":
            case "PROJECT":
                return "ESSAY";
            default:
                Log.w("DBHelper", "Unknown grade_type \"" + raw + "\", using CURRENT");
                return "CURRENT";
        }
    }

    

    
    public void reassignAssignmentId(String localId, String serverId) {
        if (localId == null || serverId == null) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues a = new ContentValues();
            a.put(COLUMN_ASSIGNMENT_ID, serverId);
            db.update(TABLE_ASSIGNMENTS, a, COLUMN_ASSIGNMENT_ID + " = ?", new String[]{localId});

            ContentValues c = new ContentValues();
            c.put(COLUMN_COMPLETION_ASSIGNMENT_ID, serverId);
            db.update(TABLE_COMPLETIONS, c, COLUMN_COMPLETION_ASSIGNMENT_ID + " = ?", new String[]{localId});

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void reassignGradeId(String localId, String serverId) {
        if (localId == null || serverId == null) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COLUMN_GRADE_ID, serverId);
        db.update(TABLE_GRADES, cv, COLUMN_GRADE_ID + " = ?", new String[]{localId});
    }

    public void reassignAttendanceId(String localId, String serverId) {
        if (localId == null || serverId == null) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COLUMN_ATTENDANCE_ID, serverId);
        db.update(TABLE_ATTENDANCE, cv, COLUMN_ATTENDANCE_ID + " = ?", new String[]{localId});
    }

    public void reassignCompletionId(String localId, String serverId) {
        if (localId == null || serverId == null) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COLUMN_COMPLETION_ID, serverId);
        db.update(TABLE_COMPLETIONS, cv, COLUMN_COMPLETION_ID + " = ?", new String[]{localId});
    }

    

    
    public void enqueueSyncOp(String entity, String op, String localId,
                              String serverId, String payloadJson, String dependsOn) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(SQ_ENTITY, entity);
        cv.put(SQ_OP, op);
        cv.put(SQ_LOCAL_ID, localId);
        cv.put(SQ_SERVER_ID, serverId);
        cv.put(SQ_PAYLOAD, payloadJson);
        cv.put(SQ_DEPENDS_ON, dependsOn);
        cv.put(SQ_ATTEMPTS, 0);
        cv.put(SQ_NEXT_ATTEMPT_AT, 0);
        cv.put(SQ_CREATED_AT, System.currentTimeMillis());
        db.insert(TABLE_SYNC_QUEUE, null, cv);
    }

    
    public void putIdMap(String entity, String localId, String serverId) {
        if (entity == null || localId == null || serverId == null) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(IDM_ENTITY, entity);
        cv.put(IDM_LOCAL_ID, localId);
        cv.put(IDM_SERVER_ID, serverId);
        db.insertWithOnConflict(TABLE_ID_MAP, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    
    public String getMappedServerId(String entity, String localId) {
        if (entity == null || localId == null) return null;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_ID_MAP, new String[]{IDM_SERVER_ID},
                    IDM_ENTITY + " = ? AND " + IDM_LOCAL_ID + " = ?",
                    new String[]{entity, localId}, null, null, null);
            if (c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    
    
    public static final String TABLE_USERS = "users";
    public static final String COLUMN_USER_ID = "id";
    public static final String COLUMN_EMAIL = "email";
    public static final String COLUMN_PASSWORD_HASH = "password_hash";
    public static final String COLUMN_FIRST_NAME = "first_name";
    public static final String COLUMN_LAST_NAME = "last_name";
    public static final String COLUMN_PATRONYMIC = "patronymic";
    public static final String COLUMN_PHONE = "phone_number";
    public static final String COLUMN_ROLE = "role";
    public static final String COLUMN_CREATED_AT = "created_at";
    public static final String COLUMN_LAST_LOGIN = "last_login_at";
    public static final String COLUMN_IS_ACTIVE = "is_active";
    public static final String COLUMN_AVATAR = "avatar_url";

    
    
    public static final String TABLE_STUDENTS = "students";
    public static final String COLUMN_STUDENT_ID = "id";
    public static final String COLUMN_USER_ID_FK = "user_id";
    public static final String COLUMN_GROUP_ID = "id";
    public static final String COLUMN_STUDENT_GROUP_ID = "group_id";
    public static final String COLUMN_ENROLLMENT_DATE = "enrollment_date";
    public static final String COLUMN_STUDENT_NUMBER = "student_id_number";

    
    
    public static final String TABLE_TEACHERS = "teachers";
    public static final String COLUMN_TEACHER_ID = "id";
    public static final String COLUMN_EMPLOYEE_ID = "employee_id";
    public static final String COLUMN_DEPARTMENT = "department";

    
    
    public static final String TABLE_GROUPS = "student_groups";
    public static final String COLUMN_GROUP_CODE = "code";
    public static final String COLUMN_GROUP_NAME = "name";
    public static final String COLUMN_COURSE_NUMBER = "course_number";
    public static final String COLUMN_SPECIALIZATION = "specialization";
    public static final String COLUMN_MAX_STUDENTS = "max_students";

    
    
    public static final String TABLE_SUBJECTS = "subjects";
    public static final String COLUMN_SUBJECT_ID = "id";
    public static final String COLUMN_SUBJECT_CODE = "code";
    public static final String COLUMN_SUBJECT_NAME = "name";
    public static final String COLUMN_DESCRIPTION = "description";
    public static final String COLUMN_TOTAL_HOURS = "total_hours";
    public static final String COLUMN_CREDITS = "credits";
    public static final String COLUMN_IS_EXAM = "is_exam";
    public static final String COLUMN_IS_CREDIT = "is_credit";

    
    
    public static final String TABLE_GRADES = "grades";
    public static final String COLUMN_GRADE_ID = "id";
    public static final String COLUMN_GRADE_STUDENT_ID = "student_id";
    public static final String COLUMN_GRADE_SUBJECT_ID = "subject_id";
    public static final String COLUMN_GRADE_TEACHER_ID = "teacher_id";
    public static final String COLUMN_GRADE_VALUE = "value";
    public static final String COLUMN_GRADE_TYPE = "grade_type";
    
    private static final String GRADE_TYPE_CHECK =
            " CHECK(" + COLUMN_GRADE_TYPE + " IN ("
                    + "'CURRENT','CONTROL','TEST','PRACTICAL','EXAM','CREDIT','HOMEWORK',"
                    + "'ESSAY','TEST_PREP','LAB','ABSENT','EXEMPT','CREDIT_PASS'))";
    public static final String COLUMN_GRADE_COMMENT = "comment";
    public static final String COLUMN_GRADE_LESSON_ID = "lesson_id";
    public static final String COLUMN_GRADE_CREATED = "created_at";
    public static final String COLUMN_GRADE_UPDATED = "updated_at";
    public static final String COLUMN_GRADE_UPDATED_BY = "updated_by";
    public static final String COLUMN_GRADE_WEIGHT = "weight";

    
    
    public static final String TABLE_ATTENDANCE = "attendance";
    public static final String COLUMN_ATTENDANCE_ID = "id";
    public static final String COLUMN_ATTENDANCE_STUDENT_ID = "student_id";
    public static final String COLUMN_ATTENDANCE_LESSON_ID = "lesson_id";
    public static final String COLUMN_ATTENDANCE_DATE = "date";
    public static final String COLUMN_ATTENDANCE_STATUS = "status";
    public static final String COLUMN_ATTENDANCE_COMMENT = "comment";
    public static final String COLUMN_ATTENDANCE_MARKED = "marked_at";
    public static final String COLUMN_ATTENDANCE_MARKED_BY = "marked_by";

    
    
    public static final String TABLE_LESSONS = "lessons";
    public static final String COLUMN_LESSON_ID = "id";
    public static final String COLUMN_LESSON_GROUP_ID = "group_id";
    public static final String COLUMN_LESSON_SUBJECT_ID = "subject_id";
    public static final String COLUMN_LESSON_TEACHER_ID = "teacher_id";
    public static final String COLUMN_DAY_OF_WEEK = "day_of_week";
    public static final String COLUMN_START_TIME = "start_time";
    public static final String COLUMN_END_TIME = "end_time";
    public static final String COLUMN_CLASSROOM = "classroom";
    public static final String COLUMN_LESSON_TYPE = "lesson_type";
    public static final String COLUMN_WEEK_NUMBER = "week_number";
    public static final String COLUMN_IS_ALTERNATING = "is_alternating_week";
    public static final String COLUMN_LESSON_TOPIC = "lesson_topic";

    
    
    public static final String TABLE_ASSIGNMENTS = "assignments";
    public static final String COLUMN_ASSIGNMENT_ID = "id";
    public static final String COLUMN_ASSIGNMENT_TITLE = "title";
    public static final String COLUMN_ASSIGNMENT_DESC = "description";
    public static final String COLUMN_ASSIGNMENT_SUBJECT_ID = "subject_id";
    public static final String COLUMN_ASSIGNMENT_TEACHER_ID = "teacher_id";
    public static final String COLUMN_ASSIGNMENT_GROUP_ID = "group_id";
    public static final String COLUMN_ASSIGNED_DATE = "assigned_date";
    public static final String COLUMN_DUE_DATE = "due_date";
    public static final String COLUMN_ASSIGNMENT_TYPE = "assignment_type";
    public static final String COLUMN_ATTACHMENTS = "attachments";
    public static final String COLUMN_MAX_POINTS = "max_points";

    
    
    public static final String TABLE_COMPLETIONS = "homework_completions";
    public static final String COLUMN_COMPLETION_ID = "id";
    public static final String COLUMN_COMPLETION_ASSIGNMENT_ID = "assignment_id";
    public static final String COLUMN_COMPLETION_STUDENT_ID = "student_id";
    public static final String COLUMN_COMPLETION_STATUS = "status";
    public static final String COLUMN_STUDENT_COMMENT = "student_comment";
    public static final String COLUMN_SUBMITTED_AT = "submitted_at";
    public static final String COLUMN_RECEIVED_POINTS = "received_points";
    public static final String COLUMN_GRADED_AT = "graded_at";

    
    
    public static final String TABLE_NOTIFICATIONS = "notifications";
    public static final String COLUMN_NOTIFICATION_ID = "id";
    public static final String COLUMN_NOTIFICATION_USER_ID = "user_id";
    public static final String COLUMN_NOTIFICATION_TITLE = "title";
    public static final String COLUMN_NOTIFICATION_MESSAGE = "message";
    public static final String COLUMN_NOTIFICATION_TYPE = "notification_type";
    public static final String COLUMN_IS_READ = "is_read";
    public static final String COLUMN_NOTIFICATION_CREATED = "created_at";
    public static final String COLUMN_READ_AT = "read_at";
    public static final String COLUMN_ACTION_URL = "action_url";

    
    
    public static final String TABLE_ANNOUNCEMENTS = "announcements";
    public static final String COLUMN_ANNOUNCEMENT_ID = "id";
    public static final String COLUMN_ANNOUNCEMENT_TITLE = "title";
    public static final String COLUMN_ANNOUNCEMENT_CONTENT = "content";
    public static final String COLUMN_AUTHOR_ID = "author_id";
    public static final String COLUMN_TARGET_GROUP_ID = "target_group_id";
    public static final String COLUMN_PRIORITY = "priority";
    public static final String COLUMN_PUBLISHED_AT = "published_at";
    public static final String COLUMN_EXPIRES_AT = "expires_at";
    public static final String COLUMN_IS_PUBLISHED = "is_published";
    public static final String COLUMN_IS_PINNED = "is_pinned";

    
    
    public static final String TABLE_ANNOUNCEMENT_READS = "announcement_reads";
    public static final String COLUMN_ANNOUNCEMENT_READ_ANN_ID = "announcement_id";
    public static final String COLUMN_ANNOUNCEMENT_READ_STUDENT_ID = "student_id";
    public static final String COLUMN_ANNOUNCEMENT_READ_AT = "read_at";

    
    
    public static final String TABLE_BREAKS = "schedule_breaks";
    public static final String COLUMN_BREAK_ID = "id";
    public static final String COLUMN_BREAK_GROUP_ID = "group_id";
    public static final String COLUMN_BREAK_DAY_OF_WEEK = "day_of_week";
    public static final String COLUMN_BREAK_START_TIME = "start_time";
    public static final String COLUMN_BREAK_END_TIME = "end_time";
    public static final String COLUMN_BREAK_LABEL = "label";

    
    
    public static final String TABLE_USER_SETTINGS = "user_settings";
    public static final String COLUMN_SETTING_NOTIFY_GRADES = "notify_new_grades";
    public static final String COLUMN_SETTING_NOTIFY_SCHEDULE = "notify_schedule_changes";
    public static final String COLUMN_SETTING_NOTIFY_HOMEWORK = "notify_homework";
    public static final String COLUMN_SETTING_NOTIFY_ANNOUNCE = "notify_announcements";
    public static final String COLUMN_SETTING_THEME = "theme";
    public static final String COLUMN_SETTING_LANGUAGE = "language";
    public static final String COLUMN_SETTING_LEARNING_SYSTEM = "learning_system";

    
    public static final String TABLE_SYNC_QUEUE = "sync_queue";
    public static final String SQ_ID = "_id";
    public static final String SQ_ENTITY = "entity";
    public static final String SQ_OP = "op";
    public static final String SQ_LOCAL_ID = "local_id";
    public static final String SQ_SERVER_ID = "server_id";
    public static final String SQ_PAYLOAD = "payload";
    public static final String SQ_DEPENDS_ON = "depends_on";
    public static final String SQ_ATTEMPTS = "attempts";
    public static final String SQ_NEXT_ATTEMPT_AT = "next_attempt_at";
    public static final String SQ_CREATED_AT = "created_at";

    public static final String TABLE_ID_MAP = "sync_id_map";
    public static final String IDM_ENTITY = "entity";
    public static final String IDM_LOCAL_ID = "local_id";
    public static final String IDM_SERVER_ID = "server_id";

    

    public DBHelper(@Nullable Context context) {
        super(context != null ? context.getApplicationContext() : null, DATABASE_NAME, null, DATABASE_VERSION);
        this.context = context != null ? context.getApplicationContext() : null;
        if (this.context != null) {
            sharedPreferences = this.context.getSharedPreferences(APP_PREFERENCES, Context.MODE_PRIVATE);
        }
    }

    @Override
    public synchronized void close() {
        
        if (this == instance) {
            return;
        }
        super.close();
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        
        
        db.enableWriteAheadLogging();
    }

    

    @Override
    public void onCreate(SQLiteDatabase db) {
        
        
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putString("last_user_uuid", UUID.randomUUID().toString());
        editor.apply();

        
        db.execSQL("CREATE TABLE " + TABLE_USERS + " (" +
                COLUMN_USER_ID + " TEXT PRIMARY KEY, " +
                COLUMN_EMAIL + " TEXT UNIQUE NOT NULL, " +
                COLUMN_PASSWORD_HASH + " TEXT NOT NULL, " +
                COLUMN_FIRST_NAME + " TEXT NOT NULL, " +
                COLUMN_LAST_NAME + " TEXT NOT NULL, " +
                COLUMN_PATRONYMIC + " TEXT, " +
                COLUMN_PHONE + " TEXT, " +
                COLUMN_ROLE + " TEXT NOT NULL, " +
                COLUMN_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                COLUMN_LAST_LOGIN + " DATETIME, " +
                COLUMN_IS_ACTIVE + " INTEGER DEFAULT 1 CHECK(" + COLUMN_IS_ACTIVE + " IN (0, 1)), " +
                COLUMN_AVATAR + " TEXT);");

        
        db.execSQL("CREATE TABLE " + TABLE_STUDENTS + " (" +
                COLUMN_STUDENT_ID + " TEXT PRIMARY KEY, " +
                COLUMN_USER_ID_FK + " TEXT NOT NULL, " +
                COLUMN_STUDENT_GROUP_ID + " TEXT, " +
                COLUMN_ENROLLMENT_DATE + " DATE, " +
                COLUMN_STUDENT_NUMBER + " TEXT UNIQUE, " +
                "FOREIGN KEY (" + COLUMN_USER_ID_FK + ") REFERENCES " + TABLE_USERS + "(" + COLUMN_USER_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_STUDENT_GROUP_ID + ") REFERENCES " + TABLE_GROUPS + "(" + COLUMN_GROUP_ID + ") ON DELETE SET NULL);");

        
        db.execSQL("CREATE TABLE " + TABLE_TEACHERS + " (" +
                COLUMN_TEACHER_ID + " TEXT PRIMARY KEY, " +
                COLUMN_USER_ID_FK + " TEXT NOT NULL, " +
                COLUMN_EMPLOYEE_ID + " TEXT UNIQUE, " +
                COLUMN_DEPARTMENT + " TEXT, " +
                "FOREIGN KEY (" + COLUMN_USER_ID_FK + ") REFERENCES " + TABLE_USERS + "(" + COLUMN_USER_ID + ") ON DELETE CASCADE);");

        
        db.execSQL("CREATE TABLE " + TABLE_GROUPS + " (" +
                COLUMN_GROUP_ID + " TEXT PRIMARY KEY, " +
                COLUMN_GROUP_CODE + " TEXT UNIQUE NOT NULL, " +
                COLUMN_GROUP_NAME + " TEXT NOT NULL, " +
                COLUMN_COURSE_NUMBER + " INTEGER NOT NULL CHECK(" + COLUMN_COURSE_NUMBER + " BETWEEN 1 AND 12), " +
                COLUMN_SPECIALIZATION + " TEXT, " +
                COLUMN_MAX_STUDENTS + " INTEGER DEFAULT 30, " +
                COLUMN_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP);");

        
        db.execSQL("CREATE TABLE " + TABLE_SUBJECTS + " (" +
                COLUMN_SUBJECT_ID + " TEXT PRIMARY KEY, " +
                COLUMN_SUBJECT_CODE + " TEXT UNIQUE NOT NULL, " +
                COLUMN_SUBJECT_NAME + " TEXT NOT NULL, " +
                COLUMN_DESCRIPTION + " TEXT, " +
                COLUMN_TOTAL_HOURS + " INTEGER DEFAULT 0, " +
                COLUMN_CREDITS + " INTEGER DEFAULT 0, " +
                COLUMN_IS_EXAM + " INTEGER DEFAULT 0 CHECK(" + COLUMN_IS_EXAM + " IN (0, 1)), " +
                COLUMN_IS_CREDIT + " INTEGER DEFAULT 0 CHECK(" + COLUMN_IS_CREDIT + " IN (0, 1)));");

        
        db.execSQL("CREATE TABLE " + TABLE_GRADES + " (" +
                COLUMN_GRADE_ID + " TEXT PRIMARY KEY, " +
                COLUMN_GRADE_STUDENT_ID + " TEXT NOT NULL, " +
                COLUMN_GRADE_SUBJECT_ID + " TEXT NOT NULL, " +
                COLUMN_GRADE_TEACHER_ID + " TEXT NOT NULL, " +
                COLUMN_GRADE_VALUE + " INTEGER NOT NULL DEFAULT 0, " +
                COLUMN_GRADE_TYPE + " TEXT NOT NULL DEFAULT 'CURRENT', " +
                COLUMN_GRADE_COMMENT + " TEXT, " +
                COLUMN_GRADE_LESSON_ID + " TEXT, " +
                COLUMN_GRADE_WEIGHT + " INTEGER DEFAULT 1, " +
                COLUMN_GRADE_CREATED + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                COLUMN_GRADE_UPDATED + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                COLUMN_GRADE_UPDATED_BY + " TEXT, " +
                "FOREIGN KEY (" + COLUMN_GRADE_STUDENT_ID + ") REFERENCES " + TABLE_STUDENTS + "(" + COLUMN_STUDENT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_GRADE_SUBJECT_ID + ") REFERENCES " + TABLE_SUBJECTS + "(" + COLUMN_SUBJECT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_GRADE_TEACHER_ID + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_GRADE_UPDATED_BY + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE SET NULL);");

        
        db.execSQL("CREATE TABLE " + TABLE_ATTENDANCE + " (" +
                COLUMN_ATTENDANCE_ID + " TEXT PRIMARY KEY, " +
                COLUMN_ATTENDANCE_STUDENT_ID + " TEXT NOT NULL, " +
                COLUMN_ATTENDANCE_LESSON_ID + " TEXT, " +
                COLUMN_ATTENDANCE_DATE + " DATE NOT NULL, " +
                COLUMN_ATTENDANCE_STATUS + " TEXT NOT NULL CHECK(" + COLUMN_ATTENDANCE_STATUS + " IN ('PRESENT', 'ABSENT', 'LATE', 'EXCUSED_ABSENT', 'EARLY_LEAVE')), " +
                COLUMN_ATTENDANCE_COMMENT + " TEXT, " +
                COLUMN_ATTENDANCE_MARKED + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                COLUMN_ATTENDANCE_MARKED_BY + " TEXT, " +
                "FOREIGN KEY (" + COLUMN_ATTENDANCE_STUDENT_ID + ") REFERENCES " + TABLE_STUDENTS + "(" + COLUMN_STUDENT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_ATTENDANCE_MARKED_BY + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE SET NULL, " +
                "UNIQUE(" + COLUMN_ATTENDANCE_STUDENT_ID + ", " + COLUMN_ATTENDANCE_DATE + ", " + COLUMN_ATTENDANCE_LESSON_ID + "));");

        
        db.execSQL("CREATE TABLE " + TABLE_LESSONS + " (" +
                COLUMN_LESSON_ID + " TEXT PRIMARY KEY, " +
                COLUMN_LESSON_GROUP_ID + " TEXT NOT NULL, " +
                COLUMN_LESSON_SUBJECT_ID + " TEXT NOT NULL, " +
                COLUMN_LESSON_TEACHER_ID + " TEXT NOT NULL, " +
                COLUMN_DAY_OF_WEEK + " INTEGER NOT NULL CHECK(" + COLUMN_DAY_OF_WEEK + " BETWEEN 1 AND 7), " +
                COLUMN_START_TIME + " TIME NOT NULL, " +
                COLUMN_END_TIME + " TIME NOT NULL, " +
                COLUMN_CLASSROOM + " TEXT, " +
                COLUMN_LESSON_TYPE + " TEXT CHECK(" + COLUMN_LESSON_TYPE + " IN ('LECTURE', 'PRACTICAL', 'LABORATORY', 'SEMINAR', 'CONSULTATION', 'EXAM', 'CREDIT')), " +
                COLUMN_WEEK_NUMBER + " INTEGER DEFAULT 1 CHECK(" + COLUMN_WEEK_NUMBER + " BETWEEN 1 AND 18), " +
                COLUMN_IS_ALTERNATING + " INTEGER DEFAULT 0 CHECK(" + COLUMN_IS_ALTERNATING + " IN (0, 1)), " +
                COLUMN_LESSON_TOPIC + " TEXT, " +
                "FOREIGN KEY (" + COLUMN_LESSON_GROUP_ID + ") REFERENCES " + TABLE_GROUPS + "(" + COLUMN_GROUP_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_LESSON_SUBJECT_ID + ") REFERENCES " + TABLE_SUBJECTS + "(" + COLUMN_SUBJECT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_LESSON_TEACHER_ID + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE CASCADE);");

        
        db.execSQL("CREATE TABLE " + TABLE_ASSIGNMENTS + " (" +
                COLUMN_ASSIGNMENT_ID + " TEXT PRIMARY KEY, " +
                COLUMN_ASSIGNMENT_TITLE + " TEXT NOT NULL, " +
                COLUMN_ASSIGNMENT_DESC + " TEXT, " +
                COLUMN_ASSIGNMENT_SUBJECT_ID + " TEXT NOT NULL, " +
                COLUMN_ASSIGNMENT_TEACHER_ID + " TEXT NOT NULL, " +
                COLUMN_ASSIGNMENT_GROUP_ID + " TEXT NOT NULL, " +
                COLUMN_ASSIGNED_DATE + " DATE NOT NULL DEFAULT (date('now')), " +
                COLUMN_DUE_DATE + " DATE, " +
                COLUMN_ASSIGNMENT_TYPE + " TEXT NOT NULL CHECK(" + COLUMN_ASSIGNMENT_TYPE + " IN ('HOMEWORK', 'PRACTICAL', 'LABORATORY', 'ESSAY', 'PROJECT', 'PREPARATION')), " +
                COLUMN_ATTACHMENTS + " TEXT, " +
                COLUMN_MAX_POINTS + " INTEGER, " +
                COLUMN_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                "FOREIGN KEY (" + COLUMN_ASSIGNMENT_SUBJECT_ID + ") REFERENCES " + TABLE_SUBJECTS + "(" + COLUMN_SUBJECT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_ASSIGNMENT_TEACHER_ID + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_ASSIGNMENT_GROUP_ID + ") REFERENCES " + TABLE_GROUPS + "(" + COLUMN_GROUP_ID + ") ON DELETE CASCADE);");

        
        db.execSQL("CREATE TABLE " + TABLE_COMPLETIONS + " (" +
                COLUMN_COMPLETION_ID + " TEXT PRIMARY KEY, " +
                COLUMN_COMPLETION_ASSIGNMENT_ID + " TEXT NOT NULL, " +
                COLUMN_COMPLETION_STUDENT_ID + " TEXT NOT NULL, " +
                COLUMN_COMPLETION_STATUS + " TEXT NOT NULL CHECK(" + COLUMN_COMPLETION_STATUS + " IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED', 'SUBMITTED')), " +
                COLUMN_STUDENT_COMMENT + " TEXT, " +
                COLUMN_ATTACHMENTS + " TEXT, " +
                COLUMN_SUBMITTED_AT + " DATETIME, " +
                COLUMN_RECEIVED_POINTS + " INTEGER, " +
                COLUMN_GRADED_AT + " DATETIME, " +
                "FOREIGN KEY (" + COLUMN_COMPLETION_ASSIGNMENT_ID + ") REFERENCES " + TABLE_ASSIGNMENTS + "(" + COLUMN_ASSIGNMENT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_COMPLETION_STUDENT_ID + ") REFERENCES " + TABLE_STUDENTS + "(" + COLUMN_STUDENT_ID + ") ON DELETE CASCADE, " +
                "UNIQUE(" + COLUMN_COMPLETION_ASSIGNMENT_ID + ", " + COLUMN_COMPLETION_STUDENT_ID + "));");

        
        db.execSQL("CREATE TABLE " + TABLE_NOTIFICATIONS + " (" +
                COLUMN_NOTIFICATION_ID + " TEXT PRIMARY KEY, " +
                COLUMN_NOTIFICATION_USER_ID + " TEXT NOT NULL, " +
                COLUMN_NOTIFICATION_TITLE + " TEXT NOT NULL, " +
                COLUMN_NOTIFICATION_MESSAGE + " TEXT NOT NULL, " +
                COLUMN_NOTIFICATION_TYPE + " TEXT NOT NULL CHECK(" + COLUMN_NOTIFICATION_TYPE + " IN ('NEW_GRADE', 'SCHEDULE_CHANGE', 'NEW_HOMEWORK', 'HOMEWORK_DEADLINE', 'ANNOUNCEMENT', 'ATTENDANCE', 'SYSTEM', 'MESSAGE')), " +
                COLUMN_IS_READ + " INTEGER DEFAULT 0 CHECK(" + COLUMN_IS_READ + " IN (0, 1)), " +
                COLUMN_NOTIFICATION_CREATED + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                COLUMN_READ_AT + " DATETIME, " +
                COLUMN_ACTION_URL + " TEXT, " +
                "FOREIGN KEY (" + COLUMN_NOTIFICATION_USER_ID + ") REFERENCES " + TABLE_USERS + "(" + COLUMN_USER_ID + ") ON DELETE CASCADE);");

        
        db.execSQL("CREATE TABLE " + TABLE_ANNOUNCEMENTS + " (" +
                COLUMN_ANNOUNCEMENT_ID + " TEXT PRIMARY KEY, " +
                COLUMN_ANNOUNCEMENT_TITLE + " TEXT NOT NULL, " +
                COLUMN_ANNOUNCEMENT_CONTENT + " TEXT NOT NULL, " +
                COLUMN_AUTHOR_ID + " TEXT NOT NULL, " +
                COLUMN_TARGET_GROUP_ID + " TEXT, " +
                COLUMN_PRIORITY + " TEXT DEFAULT 'NORMAL' CHECK(" + COLUMN_PRIORITY + " IN ('LOW', 'NORMAL', 'IMPORTANT', 'URGENT')), " +
                COLUMN_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                COLUMN_PUBLISHED_AT + " DATETIME, " +
                COLUMN_EXPIRES_AT + " DATETIME, " +
                COLUMN_IS_PUBLISHED + " INTEGER DEFAULT 0 CHECK(" + COLUMN_IS_PUBLISHED + " IN (0, 1)), " +
                COLUMN_IS_PINNED + " INTEGER DEFAULT 0 CHECK(" + COLUMN_IS_PINNED + " IN (0, 1)), " +
                COLUMN_ATTACHMENTS + " TEXT, " +
                "FOREIGN KEY (" + COLUMN_AUTHOR_ID + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_TARGET_GROUP_ID + ") REFERENCES " + TABLE_GROUPS + "(" + COLUMN_GROUP_ID + ") ON DELETE CASCADE);");

        
        db.execSQL("CREATE TABLE " + TABLE_ANNOUNCEMENT_READS + " (" +
                COLUMN_ANNOUNCEMENT_READ_ANN_ID + " TEXT NOT NULL, " +
                COLUMN_ANNOUNCEMENT_READ_STUDENT_ID + " TEXT NOT NULL, " +
                COLUMN_ANNOUNCEMENT_READ_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                "PRIMARY KEY (" + COLUMN_ANNOUNCEMENT_READ_ANN_ID + ", " + COLUMN_ANNOUNCEMENT_READ_STUDENT_ID + "), " +
                "FOREIGN KEY (" + COLUMN_ANNOUNCEMENT_READ_ANN_ID + ") REFERENCES " + TABLE_ANNOUNCEMENTS + "(" + COLUMN_ANNOUNCEMENT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_ANNOUNCEMENT_READ_STUDENT_ID + ") REFERENCES " + TABLE_STUDENTS + "(" + COLUMN_STUDENT_ID + ") ON DELETE CASCADE);");

        
        db.execSQL("CREATE TABLE " + TABLE_BREAKS + " (" +
                COLUMN_BREAK_ID + " TEXT PRIMARY KEY, " +
                COLUMN_BREAK_GROUP_ID + " TEXT, " +
                COLUMN_BREAK_DAY_OF_WEEK + " INTEGER CHECK(" + COLUMN_BREAK_DAY_OF_WEEK + " BETWEEN 1 AND 7), " +
                COLUMN_BREAK_START_TIME + " TIME NOT NULL, " +
                COLUMN_BREAK_END_TIME + " TIME NOT NULL, " +
                COLUMN_BREAK_LABEL + " TEXT, " +
                "FOREIGN KEY (" + COLUMN_BREAK_GROUP_ID + ") REFERENCES " + TABLE_GROUPS + "(" + COLUMN_GROUP_ID + ") ON DELETE CASCADE);");

        
        db.execSQL("CREATE TABLE " + TABLE_USER_SETTINGS + " (" +
                COLUMN_USER_ID + " TEXT PRIMARY KEY, " +
                COLUMN_SETTING_NOTIFY_GRADES + " INTEGER DEFAULT 1 CHECK(" + COLUMN_SETTING_NOTIFY_GRADES + " IN (0, 1)), " +
                COLUMN_SETTING_NOTIFY_SCHEDULE + " INTEGER DEFAULT 1 CHECK(" + COLUMN_SETTING_NOTIFY_SCHEDULE + " IN (0, 1)), " +
                COLUMN_SETTING_NOTIFY_HOMEWORK + " INTEGER DEFAULT 1 CHECK(" + COLUMN_SETTING_NOTIFY_HOMEWORK + " IN (0, 1)), " +
                COLUMN_SETTING_NOTIFY_ANNOUNCE + " INTEGER DEFAULT 1 CHECK(" + COLUMN_SETTING_NOTIFY_ANNOUNCE + " IN (0, 1)), " +
                COLUMN_SETTING_THEME + " TEXT DEFAULT 'light' CHECK(" + COLUMN_SETTING_THEME + " IN ('light', 'dark', 'system')), " +
                COLUMN_SETTING_LANGUAGE + " TEXT DEFAULT 'ru', " +
                COLUMN_SETTING_LEARNING_SYSTEM + " TEXT DEFAULT 'trimester', " +
                "FOREIGN KEY (" + COLUMN_USER_ID + ") REFERENCES " + TABLE_USERS + "(" + COLUMN_USER_ID + ") ON DELETE CASCADE);");

        
        
        createIndexes(db);
        
        
        
        createTriggers(db);
        createSyncTables(db);
        seedDatabase(db);
    }

    
    private void createSyncTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_SYNC_QUEUE + " (" +
                SQ_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                SQ_ENTITY + " TEXT NOT NULL, " +
                SQ_OP + " TEXT NOT NULL, " +
                SQ_LOCAL_ID + " TEXT, " +
                SQ_SERVER_ID + " TEXT, " +
                SQ_PAYLOAD + " TEXT, " +
                SQ_DEPENDS_ON + " TEXT, " +
                SQ_ATTEMPTS + " INTEGER NOT NULL DEFAULT 0, " +
                SQ_NEXT_ATTEMPT_AT + " INTEGER NOT NULL DEFAULT 0, " +
                SQ_CREATED_AT + " INTEGER NOT NULL DEFAULT 0);");
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_ID_MAP + " (" +
                IDM_ENTITY + " TEXT NOT NULL, " +
                IDM_LOCAL_ID + " TEXT NOT NULL, " +
                IDM_SERVER_ID + " TEXT NOT NULL, " +
                "PRIMARY KEY (" + IDM_ENTITY + ", " + IDM_LOCAL_ID + "));");
    }

    private void createIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX idx_users_email ON " + TABLE_USERS + "(" + COLUMN_EMAIL + ");");
        db.execSQL("CREATE INDEX idx_users_role ON " + TABLE_USERS + "(" + COLUMN_ROLE + ");");
        db.execSQL("CREATE INDEX idx_students_group ON " + TABLE_STUDENTS + "(" + COLUMN_GROUP_ID + ");");
        db.execSQL("CREATE INDEX idx_grades_student ON " + TABLE_GRADES + "(" + COLUMN_GRADE_STUDENT_ID + ");");
        db.execSQL("CREATE INDEX idx_grades_subject ON " + TABLE_GRADES + "(" + COLUMN_GRADE_SUBJECT_ID + ");");
        db.execSQL("CREATE INDEX idx_attendance_student_date ON " + TABLE_ATTENDANCE + "(" + COLUMN_ATTENDANCE_STUDENT_ID + ", " + COLUMN_ATTENDANCE_DATE + ");");
        db.execSQL("CREATE INDEX idx_lessons_group_day ON " + TABLE_LESSONS + "(" + COLUMN_LESSON_GROUP_ID + ", " + COLUMN_DAY_OF_WEEK + ");");
        db.execSQL("CREATE INDEX idx_assignments_due_date ON " + TABLE_ASSIGNMENTS + "(" + COLUMN_DUE_DATE + ");");
        db.execSQL("CREATE INDEX idx_notifications_user ON " + TABLE_NOTIFICATIONS + "(" + COLUMN_NOTIFICATION_USER_ID + ", " + COLUMN_IS_READ + ");");
    }

    private void createTriggers(SQLiteDatabase db) {
        
        db.execSQL("CREATE TRIGGER create_user_settings " +
                "AFTER INSERT ON " + TABLE_USERS + " " +
                "BEGIN " +
                "INSERT INTO " + TABLE_USER_SETTINGS + " (" + COLUMN_USER_ID + ") VALUES (NEW." + COLUMN_USER_ID + "); " +
                "END;");

        
        db.execSQL("CREATE TRIGGER update_grade_timestamp " +
                "AFTER UPDATE ON " + TABLE_GRADES + " " +
                "BEGIN " +
                "UPDATE " + TABLE_GRADES + " SET " + COLUMN_GRADE_UPDATED + " = CURRENT_TIMESTAMP WHERE " + COLUMN_GRADE_ID + " = NEW." + COLUMN_GRADE_ID + "; " +
                "END;");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 14) {
            db.execSQL("ALTER TABLE " + TABLE_USER_SETTINGS + " ADD COLUMN " + COLUMN_SETTING_LEARNING_SYSTEM + " TEXT DEFAULT 'trimester'");
        }
        if (oldVersion < 15) {
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_GRADES);
            db.execSQL("CREATE TABLE " + TABLE_GRADES + " (" +
                    COLUMN_GRADE_ID + " TEXT PRIMARY KEY, " +
                    COLUMN_GRADE_STUDENT_ID + " TEXT NOT NULL, " +
                    COLUMN_GRADE_SUBJECT_ID + " TEXT NOT NULL, " +
                    COLUMN_GRADE_TEACHER_ID + " TEXT NOT NULL, " +
                    COLUMN_GRADE_VALUE + " INTEGER NOT NULL DEFAULT 0, " +
                    COLUMN_GRADE_TYPE + " TEXT NOT NULL DEFAULT 'CURRENT', " +
                    COLUMN_GRADE_COMMENT + " TEXT, " +
                    COLUMN_GRADE_LESSON_ID + " TEXT, " +
                    COLUMN_GRADE_WEIGHT + " INTEGER DEFAULT 1, " +
                    COLUMN_GRADE_CREATED + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                    COLUMN_GRADE_UPDATED + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                    COLUMN_GRADE_UPDATED_BY + " TEXT, " +
                    "FOREIGN KEY (" + COLUMN_GRADE_STUDENT_ID + ") REFERENCES " + TABLE_STUDENTS + "(" + COLUMN_STUDENT_ID + ") ON DELETE CASCADE, " +
                    "FOREIGN KEY (" + COLUMN_GRADE_SUBJECT_ID + ") REFERENCES " + TABLE_SUBJECTS + "(" + COLUMN_SUBJECT_ID + ") ON DELETE CASCADE, " +
                    "FOREIGN KEY (" + COLUMN_GRADE_TEACHER_ID + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE CASCADE, " +
                    "FOREIGN KEY (" + COLUMN_GRADE_UPDATED_BY + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE SET NULL);");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_grades_student ON " + TABLE_GRADES + "(" + COLUMN_GRADE_STUDENT_ID + ");");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_grades_subject ON " + TABLE_GRADES + "(" + COLUMN_GRADE_SUBJECT_ID + ");");
        }
        if (oldVersion < 16) {
            db.execSQL("UPDATE " + TABLE_NOTIFICATIONS + " SET message = REPLACE(message, ' (CONTROL)', ' (Контрольная)') WHERE message LIKE '% (CONTROL)%'");
            db.execSQL("UPDATE " + TABLE_NOTIFICATIONS + " SET message = REPLACE(message, ' (CURRENT)', '') WHERE message LIKE '% (CURRENT)%'");
            db.execSQL("UPDATE " + TABLE_NOTIFICATIONS + " SET message = REPLACE(message, ' (TEST)', ' (Тест)') WHERE message LIKE '% (TEST)%'");
            db.execSQL("UPDATE " + TABLE_NOTIFICATIONS + " SET message = REPLACE(message, ' (PRACTICAL)', ' (Практическая)') WHERE message LIKE '% (PRACTICAL)%'");
            db.execSQL("UPDATE " + TABLE_NOTIFICATIONS + " SET message = REPLACE(message, ' (EXAM)', ' (Экзамен)') WHERE message LIKE '% (EXAM)%'");
            db.execSQL("UPDATE " + TABLE_NOTIFICATIONS + " SET message = REPLACE(message, ' (HOMEWORK)', ' (Домашнее задание)') WHERE message LIKE '% (HOMEWORK)%'");
            db.execSQL("UPDATE " + TABLE_NOTIFICATIONS + " SET message = REPLACE(message, ' (CREDIT_PASS)', ' (Зач)') WHERE message LIKE '% (CREDIT_PASS)%'");
            db.execSQL("UPDATE " + TABLE_NOTIFICATIONS + " SET message = REPLACE(message, ' (CREDIT)', ' (Зачёт)') WHERE message LIKE '% (CREDIT)%'");
        }
        if (oldVersion < 19) {
            migratePasswordsToBcrypt(db);
        }
        if (oldVersion < 20) {
            createSyncTables(db);
        }
        if (oldVersion < 21) {
            recreateGradesTableWithExtendedTypes(db);
        }
    }

    
    private void recreateGradesTableWithExtendedTypes(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE " + TABLE_GRADES + " RENAME TO grades_migration_old");
        db.execSQL("CREATE TABLE " + TABLE_GRADES + " (" +
                COLUMN_GRADE_ID + " TEXT PRIMARY KEY, " +
                COLUMN_GRADE_STUDENT_ID + " TEXT NOT NULL, " +
                COLUMN_GRADE_SUBJECT_ID + " TEXT NOT NULL, " +
                COLUMN_GRADE_TEACHER_ID + " TEXT NOT NULL, " +
                COLUMN_GRADE_VALUE + " INTEGER NOT NULL DEFAULT 0, " +
                COLUMN_GRADE_TYPE + " TEXT NOT NULL DEFAULT 'CURRENT'" + GRADE_TYPE_CHECK + ", " +
                COLUMN_GRADE_COMMENT + " TEXT, " +
                COLUMN_GRADE_LESSON_ID + " TEXT, " +
                COLUMN_GRADE_WEIGHT + " INTEGER DEFAULT 1, " +
                COLUMN_GRADE_CREATED + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                COLUMN_GRADE_UPDATED + " DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                COLUMN_GRADE_UPDATED_BY + " TEXT, " +
                "FOREIGN KEY (" + COLUMN_GRADE_STUDENT_ID + ") REFERENCES " + TABLE_STUDENTS + "(" + COLUMN_STUDENT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_GRADE_SUBJECT_ID + ") REFERENCES " + TABLE_SUBJECTS + "(" + COLUMN_SUBJECT_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_GRADE_TEACHER_ID + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE CASCADE, " +
                "FOREIGN KEY (" + COLUMN_GRADE_UPDATED_BY + ") REFERENCES " + TABLE_TEACHERS + "(" + COLUMN_TEACHER_ID + ") ON DELETE SET NULL)");
        Cursor c = null;
        try {
            c = db.rawQuery("SELECT * FROM grades_migration_old", null);
            while (c.moveToNext()) {
                ContentValues cv = new ContentValues();
                for (String col : c.getColumnNames()) {
                    int idx = c.getColumnIndex(col);
                    if (COLUMN_GRADE_TYPE.equals(col)) {
                        cv.put(col, normalizeGradeTypeForStorage(c.getString(idx)));
                    } else {
                        int type = c.getType(idx);
                        if (type == Cursor.FIELD_TYPE_NULL) continue;
                        if (type == Cursor.FIELD_TYPE_STRING) cv.put(col, c.getString(idx));
                        else if (type == Cursor.FIELD_TYPE_INTEGER) cv.put(col, c.getLong(idx));
                        else if (type == Cursor.FIELD_TYPE_FLOAT) cv.put(col, c.getDouble(idx));
                    }
                }
                db.insert(TABLE_GRADES, null, cv);
            }
        } finally {
            if (c != null) c.close();
        }
        db.execSQL("DROP TABLE grades_migration_old");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_grades_student ON " + TABLE_GRADES + "(" + COLUMN_GRADE_STUDENT_ID + ");");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_grades_subject ON " + TABLE_GRADES + "(" + COLUMN_GRADE_SUBJECT_ID + ");");
    }

    private void migratePasswordsToBcrypt(SQLiteDatabase db) {
        Cursor cursor = db.query(TABLE_USERS,
                new String[]{COLUMN_USER_ID, COLUMN_PASSWORD_HASH},
                null, null, null, null, null);
        while (cursor.moveToNext()) {
            String userId = cursor.getString(0);
            String storedPassword = cursor.getString(1);
            if (storedPassword == null || storedPassword.isEmpty() || PasswordHasher.isBcryptHash(storedPassword)) {
                continue;
            }
            ContentValues values = new ContentValues();
            values.put(COLUMN_PASSWORD_HASH, PasswordHasher.hash(storedPassword));
            db.update(TABLE_USERS, values, COLUMN_USER_ID + " = ?", new String[]{userId});
        }
        cursor.close();
    }

    private void seedDatabase(SQLiteDatabase db) {

        
        
        

        
        String t1  = "teacher-001";   
        String t2  = "teacher-002";   
        String t3  = "teacher-003";   
        String t4  = "teacher-004";   
        String t5  = "teacher-005";   
        String t6  = "teacher-006";   
        String t7  = "teacher-007";   
        String t8  = "teacher-008";   
        String t9  = "teacher-009";   
        String t10 = "teacher-010";   
        String ta  = "teacher-admin-001"; 

        
        String g1 = "group-001";   
        String g2 = "group-002";   
        String g3 = "group-003";   
        String g4 = "group-004";   

        
        String s1  = "subj-001";   
        String s2  = "subj-002";   
        String s3  = "subj-003";   
        String s4  = "subj-004";   
        String s5  = "subj-005";   
        String s6  = "subj-006";   
        String s7  = "subj-007";   
        String s8  = "subj-008";   
        String s9  = "subj-009";   
        String s10 = "subj-010";   
        String s11 = "subj-011";   
        String s12 = "subj-012";   
        String s13 = "subj-013";   
        String s14 = "subj-014";   

        
        
        
        
        
        

        
        
        
        String defaultTeacherPasswordHash = PasswordHasher.hash("123456");
        String defaultStudentPasswordHash = PasswordHasher.hash("pass");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t1+"','ivanov@school.ru','"+ defaultTeacherPasswordHash +"','Иван','Иванов','Иванович','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t2+"','petrova@school.ru','"+ defaultTeacherPasswordHash +"','Светлана','Петрова','Викторовна','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t3+"','sidorov@school.ru','"+ defaultTeacherPasswordHash +"','Алексей','Сидоров','Михайлович','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t4+"','kuznetsova@school.ru','"+ defaultTeacherPasswordHash +"','Елена','Кузнецова','Андреевна','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t5+"','morozov@school.ru','"+ defaultTeacherPasswordHash +"','Дмитрий','Морозов','Сергеевич','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t6+"','belova@school.ru','"+ defaultTeacherPasswordHash +"','Ольга','Белова','Николаевна','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t7+"','kozlov@school.ru','"+ defaultTeacherPasswordHash +"','Андрей','Козлов','Борисович','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t8+"','grigorieva@school.ru','"+ defaultTeacherPasswordHash +"','Анна','Григорьева','Владимировна','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t9+"','fedorov@school.ru','"+ defaultTeacherPasswordHash +"','Павел','Фёдоров','Романович','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+t10+"','semyonova@school.ru','"+ defaultTeacherPasswordHash +"','Ирина','Семёнова','Дмитриевна','TEACHER','default_avatar')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+ta+"','admin@school.ru','"+ defaultTeacherPasswordHash +"','Алексей','Системов','Сергеевич','TEACHER,STUDENT','default_avatar')");

        
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t1+"','"+t1+"','EMP-001','Кафедра математики')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t2+"','"+t2+"','EMP-002','Кафедра русского языка и литературы')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t3+"','"+t3+"','EMP-003','Кафедра физики')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t4+"','"+t4+"','EMP-004','Кафедра информатики')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t5+"','"+t5+"','EMP-005','Кафедра иностранных языков')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t6+"','"+t6+"','EMP-006','Кафедра химии и биологии')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t7+"','"+t7+"','EMP-007','Кафедра истории и обществознания')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t8+"','"+t8+"','EMP-008','Кафедра географии')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t9+"','"+t9+"','EMP-009','Кафедра физической культуры')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+t10+"','"+t10+"','EMP-010','Кафедра ОБЖ')");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_TEACHERS + " (id,user_id,employee_id,department) VALUES ('"+ta+"','"+ta+"','EMP-ADMIN','Кафедра информатики')");

        
        
        
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_GROUPS + " (id,code,name,course_number,specialization,max_students) VALUES ('"+g1+"','7А','7 А класс',1,'Основное общее',32)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_GROUPS + " (id,code,name,course_number,specialization,max_students) VALUES ('"+g2+"','9Б','9 Б класс',2,'Основное общее',30)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_GROUPS + " (id,code,name,course_number,specialization,max_students) VALUES ('"+g3+"','11А','11 А класс',3,'Среднее общее',28)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_GROUPS + " (id,code,name,course_number,specialization,max_students) VALUES ('"+g4+"','ИВТ-21','Информатика и ВТ',2,'Программирование',28)");

        
        
        
        String[][] students7A = {
            {"student-001","Кузнецов","Дмитрий","Алексеевич"},
            {"student-002","Попова","Елена","Сергеевна"},
            {"student-003","Новиков","Игорь","Павлович"},
            {"student-004","Морозова","Татьяна","Владимировна"},
            {"student-005","Федотов","Сергей","Иванович"},
            {"student-006","Белова","Ольга","Андреевна"},
            {"student-007","Кузьмин","Артём","Викторович"},
            {"student-008","Соколова","Наталья","Денисовна"},
            {"student-009","Зайцев","Павел","Михайлович"},
            {"student-010","Васильева","Алина","Олеговна"}
        };
        String[][] students9B = {
            {"student-011","Титов","Андрей","Борисович"},
            {"student-012","Крылова","Юлия","Анатольевна"},
            {"student-013","Медведев","Никита","Романович"},
            {"student-014","Фролова","Анастасия","Геннадьевна"},
            {"student-015","Игнатов","Максим","Евгеньевич"},
            {"student-016","Громов","Денис","Олегович"},
            {"student-017","Калинина","Ирина","Сергеевна"},
            {"student-018","Щербаков","Антон","Владимирович"}
        };
        String[][] students11A = {
            {"student-019","Воробьёв","Константин","Алексеевич"},
            {"student-020","Кириллова","Марина","Дмитриевна"},
            {"student-021","Фомин","Владислав","Игоревич"},
            {"student-022","Панова","Екатерина","Павловна"},
            {"student-023","Савельев","Роман","Олегович"},
            {"student-024","Тарасова","Анна","Валерьевна"},
            {"student-025","Гусев","Вадим","Станиславович"},
            {"student-026","Жукова","Людмила","Александровна"}
        };
        String[][] studentsIVT = {
            {"student-027","Степанов","Владимир","Иванович"},
            {"student-028","Филиппова","Оксана","Михайловна"},
            {"student-029","Козлов","Андрей","Сергеевич"},
            {"student-030","Абрамова","Валентина","Николаевна"},
            {"student-031","Миронов","Евгений","Дмитриевич"},
            {"student-032","Давыдова","Софья","Григорьевна"},
            {"student-033","Орлов","Георгий","Аркадьевич"},
            {"student-034","Тимофеева","Вера","Борисовна"},
            {"student-035","Никитин","Илья","Максимович"},
            {"student-036","Горбунова","Полина","Витальевна"}
        };

        
        for (String[] s : students7A) {
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+s[0]+"','"+s[0]+"@school.ru','"+ defaultStudentPasswordHash +"','"+s[2]+"','"+s[1]+"','"+s[3]+"','STUDENT','default_avatar')");
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_STUDENTS + " (id,user_id,group_id,student_id_number,enrollment_date) VALUES ('"+s[0]+"','"+s[0]+"','"+g1+"','ST-"+s[0].substring(8)+"','2024-09-01')");
        }
        
        for (String[] s : students9B) {
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+s[0]+"','"+s[0]+"@school.ru','"+ defaultStudentPasswordHash +"','"+s[2]+"','"+s[1]+"','"+s[3]+"','STUDENT','default_avatar')");
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_STUDENTS + " (id,user_id,group_id,student_id_number,enrollment_date) VALUES ('"+s[0]+"','"+s[0]+"','"+g2+"','ST-"+s[0].substring(8)+"','2023-09-01')");
        }
        
        for (String[] s : students11A) {
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+s[0]+"','"+s[0]+"@school.ru','"+ defaultStudentPasswordHash +"','"+s[2]+"','"+s[1]+"','"+s[3]+"','STUDENT','default_avatar')");
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_STUDENTS + " (id,user_id,group_id,student_id_number,enrollment_date) VALUES ('"+s[0]+"','"+s[0]+"','"+g3+"','ST-"+s[0].substring(8)+"','2022-09-01')");
        }
        
        for (String[] s : studentsIVT) {
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_USERS + " (id,email,password_hash,first_name,last_name,patronymic,role,avatar_url) VALUES ('"+s[0]+"','"+s[0]+"@school.ru','"+ defaultStudentPasswordHash +"','"+s[2]+"','"+s[1]+"','"+s[3]+"','STUDENT','default_avatar')");
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_STUDENTS + " (id,user_id,group_id,student_id_number,enrollment_date) VALUES ('"+s[0]+"','"+s[0]+"','"+g4+"','ST-"+s[0].substring(8)+"','2022-09-01')");
        }
        
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_STUDENTS + " (id,user_id,group_id,student_id_number,enrollment_date) VALUES ('student-admin-001','"+ta+"','"+g1+"','ST-ADMIN','2024-09-01')");

        
        
        
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s1+"','ALG','Алгебра',110,4,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s2+"','GEO','Геометрия',100,3,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s3+"','RUS','Русский язык',60,2,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s4+"','LIT','Литература',50,2,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s5+"','PHY','Физика',80,3,1)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s6+"','INF','Информатика',70,2,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s7+"','ENG','Английский язык',60,2,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s8+"','CHE','Химия',60,2,1)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s9+"','HIS','История',50,2,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s10+"','BIO','Биология',50,2,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s11+"','SOC','Обществознание',40,2,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s12+"','GEOG','География',40,2,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s13+"','PE','Физкультура',80,1,0)");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SUBJECTS + " (id,code,name,total_hours,credits,is_exam) VALUES ('"+s14+"','OBZH','ОБЖ',30,1,0)");

        
        
        
        
        
        
        
        
        
        
        
        
        
        
        
        

        
        String[][] lessons = {
            
            {"lesson-001",g1,s1,t1, "1","08:30","10:00","к.201","LECTURE","1","Линейные уравнения"},
            {"lesson-002",g1,s3,t2, "1","10:10","11:40","к.204","LECTURE","1","Главные члены предложения"},
            {"lesson-003",g1,s7,t5, "1","11:55","13:25","к.105","PRACTICAL","1","Present Simple — утверждения"},
            {"lesson-004",g1,s5,t3, "1","13:35","15:05","к.101","LECTURE","1","Механическое движение"},
            {"lesson-005",g1,s13,t9,"1","15:15","16:45","спортзал","PRACTICAL","1","Лёгкая атлетика — бег 60м"},
            
            {"lesson-006",g1,s2,t1, "2","08:30","10:00","к.201","LECTURE","1","Треугольники и их виды"},
            {"lesson-007",g1,s6,t4, "2","10:10","11:40","к.301","PRACTICAL","1","Основы алгоритмизации"},
            {"lesson-008",g1,s3,t2, "2","11:55","13:25","к.204","PRACTICAL","1","Правописание приставок"},
            {"lesson-009",g1,s9,t7, "2","13:35","15:05","к.205","LECTURE","1","Древний Египет"},
            
            {"lesson-010",g1,s1,t1, "3","08:30","10:00","к.201","PRACTICAL","1","Решение задач с уравнениями"},
            {"lesson-011",g1,s5,t3, "3","10:10","11:40","к.101","LABORATORY","1","Измерение скорости"},
            {"lesson-012",g1,s4,t2, "3","11:55","13:25","к.204","LECTURE","1","Былины — жанр фольклора"},
            {"lesson-013",g1,s14,t10,"3","13:35","15:05","к.104","LECTURE","1","ПДД — правила для пешеходов"},
            
            {"lesson-014",g1,s2,t1, "4","08:30","10:00","к.201","LECTURE","1","Признаки равенства треугольников"},
            {"lesson-015",g1,s8,t6, "4","10:10","11:40","к.102","LECTURE","1","Химия вокруг нас"},
            {"lesson-016",g1,s6,t4, "4","11:55","13:25","к.301","LECTURE","1","Компьютерные сети"},
            {"lesson-017",g1,s10,t6,"4","13:35","15:05","к.102","LECTURE","1","Разнообразие живой природы"},
            
            {"lesson-018",g1,s1,t1, "5","08:30","10:00","к.201","LECTURE","1","Функция y=kx+b"},
            {"lesson-019",g1,s12,t8,"5","10:10","11:40","к.203","LECTURE","1","Материки и океаны"},
            {"lesson-020",g1,s7,t5, "5","11:55","13:25","к.105","LECTURE","1","Модальные глаголы"},
            {"lesson-021",g1,s13,t9,"5","13:35","15:05","спортзал","PRACTICAL","1","Подвижные игры с мячом"},

            
            {"lesson-022",g2,s1,t1, "1","08:30","10:00","к.202","LECTURE","1","Квадратные неравенства"},
            {"lesson-023",g2,s5,t3, "1","10:10","11:40","к.102","LECTURE","1","Законы Ньютона"},
            {"lesson-024",g2,s8,t6, "1","11:55","13:25","к.103","LECTURE","1","Периодический закон Менделеева"},
            {"lesson-025",g2,s7,t5, "1","13:35","15:05","к.106","PRACTICAL","1","Passive Voice"},
            
            {"lesson-026",g2,s2,t1, "2","08:30","10:00","к.202","LECTURE","1","Теорема Пифагора"},
            {"lesson-027",g2,s6,t4, "2","10:10","11:40","к.302","PRACTICAL","1","Программирование на Python"},
            {"lesson-028",g2,s9,t7, "2","11:55","13:25","к.205","LECTURE","1","Пётр I — реформы"},
            {"lesson-029",g2,s13,t9,"2","13:35","15:05","спортзал","PRACTICAL","1","Волейбол — подача мяча"},
            
            {"lesson-030",g2,s1,t1, "3","08:30","10:00","к.202","PRACTICAL","1","Метод интервалов"},
            {"lesson-031",g2,s3,t2, "3","10:10","11:40","к.205","LECTURE","1","Стили речи"},
            {"lesson-032",g2,s7,t5, "3","11:55","13:25","к.106","LECTURE","1","Conditional sentences"},
            {"lesson-033",g2,s11,t7,"3","13:35","15:05","к.206","LECTURE","1","Права и обязанности граждан"},
            
            {"lesson-034",g2,s2,t1, "4","08:30","10:00","к.202","LECTURE","1","Векторы на плоскости"},
            {"lesson-035",g2,s4,t2, "4","10:10","11:40","к.205","SEMINAR","1","Анализ стихотворений"},
            {"lesson-036",g2,s10,t6,"4","11:55","13:25","к.103","LECTURE","1","Генетика. Основные понятия"},
            {"lesson-037",g2,s12,t8,"4","13:35","15:05","к.203","LECTURE","1","Климатические пояса мира"},
            
            {"lesson-038",g2,s1,t1, "5","08:30","10:00","к.202","LECTURE","1","Рациональные уравнения"},
            {"lesson-039",g2,s14,t10,"5","10:10","11:40","к.104","LECTURE","1","Чрезвычайные ситуации"},
            {"lesson-040",g2,s6,t4, "5","11:55","13:25","к.302","PRACTICAL","1","Создание веб-страниц"},
            {"lesson-041",g2,s5,t3, "5","13:35","15:05","к.102","LABORATORY","1","Измерение силы Архимеда"},

            
            {"lesson-042",g3,s1,t1, "1","08:30","10:00","к.203","LECTURE","1","Интегралы"},
            {"lesson-043",g3,s3,t2, "1","10:10","11:40","к.206","LECTURE","1","Текст как речевое произведение"},
            {"lesson-044",g3,s14,t10,"1","11:55","13:25","к.104","LECTURE","1","Воинская обязанность"},
            {"lesson-045",g3,s7,t5, "1","13:35","15:05","к.107","PRACTICAL","1","Academic writing"},
            
            {"lesson-046",g3,s2,t1, "2","08:30","10:00","к.203","LECTURE","1","Производные высших порядков"},
            {"lesson-047",g3,s8,t6, "2","10:10","11:40","к.103","LABORATORY","1","Качественные реакции"},
            {"lesson-048",g3,s6,t4, "2","11:55","13:25","к.303","PRACTICAL","1","Алгоритмы сортировки"},
            {"lesson-049",g3,s5,t3, "2","13:35","15:05","к.103","LABORATORY","1","Электрические цепи"},
            
            {"lesson-050",g3,s1,t1, "3","08:30","10:00","к.203","PRACTICAL","1","Вычисление интегралов"},
            {"lesson-051",g3,s10,t6,"3","10:10","11:40","к.103","LECTURE","1","Эволюция человека"},
            {"lesson-052",g3,s11,t7,"3","11:55","13:25","к.206","LECTURE","1","Экономика и государство"},
            {"lesson-053",g3,s13,t9,"3","13:35","15:05","спортзал","PRACTICAL","1","Баскетбол — тактика защиты"},
            
            {"lesson-054",g3,s2,t1, "4","08:30","10:00","к.203","LECTURE","1","Исследование функций"},
            {"lesson-055",g3,s4,t2, "4","10:10","11:40","к.206","LECTURE","1","Творчество Булгакова"},
            {"lesson-056",g3,s9,t7, "4","11:55","13:25","к.205","LECTURE","1","Великая Отечественная война"},
            {"lesson-057",g3,s12,t8,"4","13:35","15:05","к.203","LECTURE","1","Глобальные проблемы человечества"},
            
            {"lesson-058",g3,s1,t1, "5","08:30","10:00","к.203","LECTURE","1","Показательные уравнения"},
            {"lesson-059",g3,s5,t3, "5","10:10","11:40","к.103","LECTURE","1","Квантовая физика"},
            {"lesson-060",g3,s7,t5, "5","11:55","13:25","к.107","PRACTICAL","1","Exam practice — письмо"},
            {"lesson-061",g3,s6,t4, "5","13:35","15:05","к.303","PRACTICAL","1","Разработка ИТ-проекта"},

            
            {"lesson-062",g4,s1,t1, "1","08:30","10:00","к.301","LECTURE","1","Определённый интеграл"},
            {"lesson-063",g4,s7,t5, "1","10:10","11:40","к.107","PRACTICAL","1","Technical English"},
            {"lesson-064",g4,s6,t4, "1","11:55","13:25","к.303","LECTURE","1","Архитектура ЭВМ"},
            {"lesson-065",g4,s5,t3, "1","13:35","15:05","к.101","LECTURE","1","Термодинамика"},
            
            {"lesson-066",g4,s2,t1, "2","08:30","10:00","к.301","LECTURE","1","Применение производной"},
            {"lesson-067",g4,s3,t2, "2","10:10","11:40","к.206","LECTURE","1","Культура речи"},
            {"lesson-068",g4,s4,t2, "2","11:55","13:25","к.206","SEMINAR","1","Деловая переписка"},
            {"lesson-069",g4,s13,t9,"2","13:35","15:05","спортзал","PRACTICAL","1","Футбол — техника паса"},
            
            {"lesson-070",g4,s1,t1, "3","08:30","10:00","к.301","PRACTICAL","1","Интегрирование по частям"},
            {"lesson-071",g4,s6,t4, "3","10:10","11:40","к.303","PRACTICAL","1","ООП на Java"},
            {"lesson-072",g4,s8,t6, "3","11:55","13:25","к.103","LECTURE","1","Химия в IT-технологиях"},
            {"lesson-073",g4,s7,t5, "3","13:35","15:05","к.107","LECTURE","1","IT vocabulary"},
            
            {"lesson-074",g4,s2,t1, "4","08:30","10:00","к.301","LECTURE","1","Интегралы в приложениях"},
            {"lesson-075",g4,s14,t10,"4","10:10","11:40","к.104","LECTURE","1","Безопасность в интернете"},
            {"lesson-076",g4,s11,t7,"4","11:55","13:25","к.206","LECTURE","1","Правовое регулирование в IT"},
            {"lesson-077",g4,s6,t4, "4","13:35","15:05","к.303","PRACTICAL","1","Базы данных SQL"},
            
            {"lesson-078",g4,s1,t1, "5","08:30","10:00","к.301","LECTURE","1","Числовые ряды"},
            {"lesson-079",g4,s10,t6,"5","10:10","11:40","к.103","LECTURE","1","Биоинформатика"},
            {"lesson-080",g4,s5,t3, "5","11:55","13:25","к.101","LABORATORY","1","Электрические измерения"},
            {"lesson-081",g4,s9,t7, "5","13:35","15:05","к.205","LECTURE","1","История вычислительной техники"}
        };

        for (String[] L : lessons) {
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_LESSONS + " (id,group_id,subject_id,teacher_id,day_of_week,start_time,end_time,classroom,lesson_type,week_number,lesson_topic) VALUES ('"
                + L[0]+"','"+L[1]+"','"+L[2]+"','"+L[3]+"',"+L[4]+",'"+L[5]+"','"+L[6]+"','"+L[7]+"','"+L[8]+"',"+L[9]+",'"+L[10]+"')");
        }

        
        String[] breaks = {"10:00","10:10","ПЕРЕМЕНА 10 МИН","11:40","11:55","ПЕРЕМЕНА 15 МИН","13:25","13:35","ПЕРЕМЕНА 10 МИН","15:05","15:15","ПЕРЕМЕНА 10 МИН"};
        int bc = 1;
        String[] allGroups = {g1, g2, g3, g4};
        for (String g : allGroups) {
            for (int d = 1; d <= 5; d++) {
                for (int b = 0; b < breaks.length; b += 3) {
                    db.execSQL("INSERT OR IGNORE INTO " + TABLE_BREAKS + " (id,group_id,day_of_week,start_time,end_time,label) VALUES ('break-"+String.format("%03d",bc++)+"','"+g+"',"+d+",'"+breaks[b]+"','"+breaks[b+1]+"','"+breaks[b+2]+"')");
                }
            }
        }

        
        
        
        int gradeCounter = 1;
        String[][] gradeData = {
            
            {"student-001",s1,t1,"5","CURRENT","2025-05-05 10:00","Отлично","lesson-001"},
            {"student-002",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-001"},
            {"student-003",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-001"},
            {"student-004",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-001"},
            {"student-005",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-001"},
            {"student-006",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-001"},
            {"student-007",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-001"},
            {"student-008",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-001"},
            {"student-009",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-001"},
            {"student-010",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-001"},
            
            {"student-001",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-010"},
            {"student-002",s1,t1,"3","CONTROL","2025-05-06 10:00","","lesson-010"},
            {"student-003",s1,t1,"2","CONTROL","2025-05-06 10:00","Плохо решил уравнения","lesson-010"},
            {"student-004",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-010"},
            {"student-005",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-010"},
            {"student-006",s1,t1,"3","CONTROL","2025-05-06 10:00","","lesson-010"},
            {"student-007",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-010"},
            {"student-008",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-010"},
            {"student-009",s1,t1,"3","CONTROL","2025-05-06 10:00","","lesson-010"},
            {"student-010",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-010"},
            
            {"student-001",s2,t1,"5","CURRENT","2025-05-07 10:00","","lesson-006"},
            {"student-002",s2,t1,"4","CURRENT","2025-05-07 10:00","","lesson-006"},
            {"student-003",s2,t1,"4","CURRENT","2025-05-07 10:00","","lesson-006"},
            {"student-004",s2,t1,"3","CURRENT","2025-05-07 10:00","","lesson-006"},
            {"student-005",s2,t1,"5","CURRENT","2025-05-07 10:00","Аккуратное построение","lesson-006"},
            {"student-006",s2,t1,"4","CURRENT","2025-05-07 10:00","","lesson-006"},
            {"student-007",s2,t1,"3","CURRENT","2025-05-07 10:00","","lesson-006"},
            {"student-008",s2,t1,"5","CURRENT","2025-05-07 10:00","","lesson-006"},
            {"student-009",s2,t1,"4","CURRENT","2025-05-07 10:00","","lesson-006"},
            {"student-010",s2,t1,"3","CURRENT","2025-05-07 10:00","","lesson-006"},
            
            {"student-001",s7,t5,"5","CURRENT","2025-05-08 10:00","Excellent!","lesson-003"},
            {"student-002",s7,t5,"4","CURRENT","2025-05-08 10:00","Good","lesson-003"},
            {"student-003",s7,t5,"3","CURRENT","2025-05-08 10:00","Needs practice","lesson-003"},
            {"student-004",s7,t5,"5","CURRENT","2025-05-08 10:00","","lesson-003"},
            {"student-005",s7,t5,"4","CURRENT","2025-05-08 10:00","","lesson-003"},
            {"student-006",s7,t5,"3","CURRENT","2025-05-08 10:00","","lesson-003"},
            {"student-007",s7,t5,"4","CURRENT","2025-05-08 10:00","Well done","lesson-003"},
            {"student-008",s7,t5,"5","CURRENT","2025-05-08 10:00","","lesson-003"},
            {"student-009",s7,t5,"3","CURRENT","2025-05-08 10:00","","lesson-003"},
            {"student-010",s7,t5,"4","CURRENT","2025-05-08 10:00","Good progress","lesson-003"},

            
            {"student-011",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-022"},
            {"student-012",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-022"},
            {"student-013",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-022"},
            {"student-014",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-022"},
            {"student-015",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-022"},
            {"student-016",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-022"},
            {"student-017",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-022"},
            {"student-018",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-022"},
            
            {"student-011",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-030"},
            {"student-012",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-030"},
            {"student-013",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-030"},
            {"student-014",s1,t1,"3","CONTROL","2025-05-06 10:00","","lesson-030"},
            {"student-015",s1,t1,"2","CONTROL","2025-05-06 10:00","Не справился с неравенствами","lesson-030"},
            {"student-016",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-030"},
            {"student-017",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-030"},
            {"student-018",s1,t1,"3","CONTROL","2025-05-06 10:00","","lesson-030"},
            
            {"student-011",s2,t1,"5","CURRENT","2025-05-07 10:00","","lesson-026"},
            {"student-012",s2,t1,"4","CURRENT","2025-05-07 10:00","","lesson-026"},
            {"student-013",s2,t1,"4","CURRENT","2025-05-07 10:00","","lesson-026"},
            {"student-014",s2,t1,"3","CURRENT","2025-05-07 10:00","","lesson-026"},
            {"student-015",s2,t1,"4","CURRENT","2025-05-07 10:00","","lesson-026"},
            {"student-016",s2,t1,"5","CURRENT","2025-05-07 10:00","","lesson-026"},
            {"student-017",s2,t1,"3","CURRENT","2025-05-07 10:00","","lesson-026"},
            {"student-018",s2,t1,"4","CURRENT","2025-05-07 10:00","","lesson-026"},

            
            {"student-019",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-042"},
            {"student-020",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-042"},
            {"student-021",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-042"},
            {"student-022",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-042"},
            {"student-023",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-042"},
            {"student-024",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-042"},
            {"student-025",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-042"},
            {"student-026",s1,t1,"5","CURRENT","2025-05-05 10:00","Отлично","lesson-042"},
            
            {"student-019",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-050"},
            {"student-020",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-050"},
            {"student-021",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-050"},
            {"student-022",s1,t1,"2","CONTROL","2025-05-06 10:00","Не готовился","lesson-050"},
            {"student-023",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-050"},
            {"student-024",s1,t1,"3","CONTROL","2025-05-06 10:00","","lesson-050"},
            {"student-025",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-050"},
            {"student-026",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-050"},
            
            {"student-019",s5,t3,"5","CURRENT","2025-05-07 10:00","","lesson-044"},
            {"student-020",s5,t3,"4","CURRENT","2025-05-07 10:00","","lesson-044"},
            {"student-021",s5,t3,"3","CURRENT","2025-05-07 10:00","","lesson-044"},
            {"student-022",s5,t3,"4","CURRENT","2025-05-07 10:00","","lesson-044"},
            {"student-023",s5,t3,"5","CURRENT","2025-05-07 10:00","","lesson-044"},
            {"student-024",s5,t3,"3","CURRENT","2025-05-07 10:00","","lesson-044"},
            {"student-025",s5,t3,"4","CURRENT","2025-05-07 10:00","","lesson-044"},
            {"student-026",s5,t3,"5","CURRENT","2025-05-07 10:00","","lesson-044"},
            
            {"student-019",s9,t7,"5","CONTROL","2025-05-08 10:00","","lesson-056"},
            {"student-020",s9,t7,"4","CONTROL","2025-05-08 10:00","","lesson-056"},
            {"student-021",s9,t7,"4","CONTROL","2025-05-08 10:00","","lesson-056"},
            {"student-022",s9,t7,"3","CONTROL","2025-05-08 10:00","","lesson-056"},
            {"student-023",s9,t7,"5","CONTROL","2025-05-08 10:00","","lesson-056"},
            {"student-024",s9,t7,"3","CONTROL","2025-05-08 10:00","","lesson-056"},
            {"student-025",s9,t7,"4","CONTROL","2025-05-08 10:00","","lesson-056"},
            {"student-026",s9,t7,"5","CONTROL","2025-05-08 10:00","","lesson-056"},

            
            {"student-027",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-028",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-029",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-030",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-031",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-032",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-033",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-034",s1,t1,"3","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-035",s1,t1,"5","CURRENT","2025-05-05 10:00","","lesson-062"},
            {"student-036",s1,t1,"4","CURRENT","2025-05-05 10:00","","lesson-062"},
            
            {"student-027",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-070"},
            {"student-028",s1,t1,"3","CONTROL","2025-05-06 10:00","","lesson-070"},
            {"student-029",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-070"},
            {"student-030",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-070"},
            {"student-031",s1,t1,"2","CONTROL","2025-05-06 10:00","Нужно повторить тему","lesson-070"},
            {"student-032",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-070"},
            {"student-033",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-070"},
            {"student-034",s1,t1,"3","CONTROL","2025-05-06 10:00","","lesson-070"},
            {"student-035",s1,t1,"5","CONTROL","2025-05-06 10:00","","lesson-070"},
            {"student-036",s1,t1,"4","CONTROL","2025-05-06 10:00","","lesson-070"},
            
            {"student-027",s6,t4,"5","CURRENT","2025-05-07 10:00","Отличный код","lesson-064"},
            {"student-028",s6,t4,"4","CURRENT","2025-05-07 10:00","","lesson-064"},
            {"student-029",s6,t4,"5","CURRENT","2025-05-07 10:00","","lesson-064"},
            {"student-030",s6,t4,"4","CURRENT","2025-05-07 10:00","","lesson-064"},
            {"student-031",s6,t4,"3","CURRENT","2025-05-07 10:00","","lesson-064"},
            {"student-032",s6,t4,"5","CURRENT","2025-05-07 10:00","","lesson-064"},
            {"student-033",s6,t4,"4","CURRENT","2025-05-07 10:00","","lesson-064"},
            {"student-034",s6,t4,"3","CURRENT","2025-05-07 10:00","","lesson-064"},
            {"student-035",s6,t4,"5","CURRENT","2025-05-07 10:00","","lesson-064"},
            {"student-036",s6,t4,"4","CURRENT","2025-05-07 10:00","","lesson-064"}
        };

        for (String[] g : gradeData) {
            String gid = "grade-" + String.format("%03d", gradeCounter++);
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_GRADES + " (id,student_id,subject_id,teacher_id,value,grade_type,weight,comment,lesson_id,created_at) VALUES ('"+gid+"','"+g[0]+"','"+g[1]+"','"+g[2]+"',"+g[3]+",'"+g[4]+"',1,'"+g[6]+"','"+g[7]+"','"+g[5]+"')");
        }

        
        
        
        int attCounter = 1;
        
        String[][] attData = {
            {"student-001","lesson-001","PRESENT","",""+t1},
            {"student-002","lesson-001","PRESENT","",""+t1},
            {"student-003","lesson-001","ABSENT","Болеет",""+t1},
            {"student-004","lesson-001","PRESENT","",""+t1},
            {"student-005","lesson-001","LATE","Опоздал на 5 мин",""+t1},
            {"student-006","lesson-001","PRESENT","",""+t1},
            {"student-007","lesson-001","PRESENT","",""+t1},
            {"student-008","lesson-001","ABSENT","",""+t1},
            {"student-009","lesson-001","PRESENT","",""+t1},
            {"student-010","lesson-001","PRESENT","",""+t1},
            
            {"student-001","lesson-006","PRESENT","",""+t1},
            {"student-002","lesson-006","PRESENT","",""+t1},
            {"student-003","lesson-006","PRESENT","Выздоровел",""+t1},
            {"student-004","lesson-006","PRESENT","",""+t1},
            {"student-005","lesson-006","PRESENT","",""+t1},
            {"student-006","lesson-006","LATE","Опоздала на 2 мин",""+t1},
            {"student-007","lesson-006","LATE","",""+t1},
            {"student-008","lesson-006","ABSENT","",""+t1},
            {"student-009","lesson-006","PRESENT","",""+t1},
            {"student-010","lesson-006","PRESENT","",""+t1},
            
            {"student-001","lesson-010","PRESENT","",""+t1},
            {"student-002","lesson-010","PRESENT","",""+t1},
            {"student-003","lesson-010","PRESENT","",""+t1},
            {"student-004","lesson-010","PRESENT","",""+t1},
            {"student-005","lesson-010","PRESENT","",""+t1},
            {"student-006","lesson-010","PRESENT","",""+t1},
            {"student-007","lesson-010","PRESENT","",""+t1},
            {"student-008","lesson-010","ABSENT","Пропустил контрольную",""+t1},
            {"student-009","lesson-010","PRESENT","",""+t1},
            {"student-010","lesson-010","PRESENT","",""+t1},

            
            {"student-011","lesson-022","PRESENT","",""+t1},
            {"student-012","lesson-022","PRESENT","",""+t1},
            {"student-013","lesson-022","ABSENT","",""+t1},
            {"student-014","lesson-022","PRESENT","",""+t1},
            {"student-015","lesson-022","LATE","",""+t1},
            {"student-016","lesson-022","PRESENT","",""+t1},
            {"student-017","lesson-022","PRESENT","",""+t1},
            {"student-018","lesson-022","ABSENT","Болеет",""+t1},
            
            {"student-011","lesson-026","PRESENT","",""+t1},
            {"student-012","lesson-026","PRESENT","",""+t1},
            {"student-013","lesson-026","ABSENT","",""+t1},
            {"student-014","lesson-026","PRESENT","",""+t1},
            {"student-015","lesson-026","PRESENT","",""+t1},
            {"student-016","lesson-026","LATE","",""+t1},
            {"student-017","lesson-026","PRESENT","",""+t1},
            {"student-018","lesson-026","ABSENT","",""+t1},
            
            {"student-011","lesson-030","PRESENT","",""+t1},
            {"student-012","lesson-030","PRESENT","",""+t1},
            {"student-013","lesson-030","PRESENT","",""+t1},
            {"student-014","lesson-030","PRESENT","",""+t1},
            {"student-015","lesson-030","PRESENT","",""+t1},
            {"student-016","lesson-030","PRESENT","",""+t1},
            {"student-017","lesson-030","PRESENT","",""+t1},
            {"student-018","lesson-030","ABSENT","Пропустил",""+t1},

            
            {"student-019","lesson-042","PRESENT","",""+t1},
            {"student-020","lesson-042","PRESENT","",""+t1},
            {"student-021","lesson-042","LATE","",""+t1},
            {"student-022","lesson-042","ABSENT","",""+t1},
            {"student-023","lesson-042","PRESENT","",""+t1},
            {"student-024","lesson-042","PRESENT","",""+t1},
            {"student-025","lesson-042","PRESENT","",""+t1},
            {"student-026","lesson-042","LATE","",""+t1},
            
            {"student-019","lesson-050","PRESENT","",""+t1},
            {"student-020","lesson-050","PRESENT","",""+t1},
            {"student-021","lesson-050","PRESENT","",""+t1},
            {"student-022","lesson-050","PRESENT","",""+t1},
            {"student-023","lesson-050","PRESENT","",""+t1},
            {"student-024","lesson-050","PRESENT","",""+t1},
            {"student-025","lesson-050","PRESENT","",""+t1},
            {"student-026","lesson-050","PRESENT","",""+t1},
            
            {"student-019","lesson-056","PRESENT","",""+t7},
            {"student-020","lesson-056","PRESENT","",""+t7},
            {"student-021","lesson-056","PRESENT","",""+t7},
            {"student-022","lesson-056","ABSENT","",""+t7},
            {"student-023","lesson-056","PRESENT","",""+t7},
            {"student-024","lesson-056","PRESENT","",""+t7},
            {"student-025","lesson-056","LATE","",""+t7},
            {"student-026","lesson-056","PRESENT","",""+t7},

            
            {"student-027","lesson-062","PRESENT","",""+t1},
            {"student-028","lesson-062","PRESENT","",""+t1},
            {"student-029","lesson-062","ABSENT","",""+t1},
            {"student-030","lesson-062","PRESENT","",""+t1},
            {"student-031","lesson-062","PRESENT","",""+t1},
            {"student-032","lesson-062","LATE","",""+t1},
            {"student-033","lesson-062","PRESENT","",""+t1},
            {"student-034","lesson-062","PRESENT","",""+t1},
            {"student-035","lesson-062","ABSENT","Болеет",""+t1},
            {"student-036","lesson-062","PRESENT","",""+t1},
            
            {"student-027","lesson-070","PRESENT","",""+t1},
            {"student-028","lesson-070","PRESENT","",""+t1},
            {"student-029","lesson-070","PRESENT","",""+t1},
            {"student-030","lesson-070","PRESENT","",""+t1},
            {"student-031","lesson-070","PRESENT","",""+t1},
            {"student-032","lesson-070","PRESENT","",""+t1},
            {"student-033","lesson-070","PRESENT","",""+t1},
            {"student-034","lesson-070","PRESENT","",""+t1},
            {"student-035","lesson-070","ABSENT","",""+t1},
            {"student-036","lesson-070","PRESENT","",""+t1},
            
            {"student-027","lesson-064","PRESENT","",""+t4},
            {"student-028","lesson-064","PRESENT","",""+t4},
            {"student-029","lesson-064","PRESENT","",""+t4},
            {"student-030","lesson-064","PRESENT","",""+t4},
            {"student-031","lesson-064","LATE","",""+t4},
            {"student-032","lesson-064","PRESENT","",""+t4},
            {"student-033","lesson-064","PRESENT","",""+t4},
            {"student-034","lesson-064","PRESENT","",""+t4},
            {"student-035","lesson-064","ABSENT","",""+t4},
            {"student-036","lesson-064","PRESENT","",""+t4}
        };

        for (String[] a : attData) {
            String aid = "att-" + String.format("%03d", attCounter++);
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_ATTENDANCE + " (id,student_id,lesson_id,date,status,comment,marked_by) VALUES ('"+aid+"','"+a[0]+"','"+a[1]+"',date('now','-1 day'),'"+a[2]+"','"+a[3]+"','"+a[4]+"')");
        }

        
        
        
        String[][] assignData = {
            
            {"assign-001","ДЗ №1 по алгебре","Решить уравнения стр.45 №12-20",s1,t1,g1,"HOMEWORK","10"},
            {"assign-002","ДЗ №2 по алгебре","Построить графики y=2x+1, y=-x+3",s1,t1,g1,"HOMEWORK","10"},
            {"assign-003","Контрольная подготовка","Повторить темы: уравнения, функции",s1,t1,g1,"HOMEWORK","10"},
            {"assign-004","Задание по геометрии","Доказать теорему Пифагора тремя способами",s2,t1,g1,"HOMEWORK","15"},
            {"assign-005","Проект \"Математика в жизни\"","Подготовить презентацию на 5-7 слайдов",s1,t1,g1,"PROJECT","20"},
            
            {"assign-006","ДЗ №1 по алгебре","Неравенства стр.78 №1-10",s1,t1,g2,"HOMEWORK","10"},
            {"assign-007","ДЗ №2 по алгебре","Квадратные уравнения стр.85 №5-15",s1,t1,g2,"HOMEWORK","10"},
            {"assign-008","Векторный практикум","Решить задачи на векторы стр.112 №3-8",s2,t1,g2,"HOMEWORK","10"},
            
            {"assign-009","ДЗ по алгебре","Интегралы — задачи №5-15",s1,t1,g3,"HOMEWORK","10"},
            {"assign-010","Подготовка к ЕГЭ","Вариант 5 — задания 12-19",s1,t1,g3,"HOMEWORK","20"},
            
            {"assign-011","Лабораторная работа","Вычисление интегралов в MathCAD",s1,t1,g4,"LABORATORY","15"},
            {"assign-012","ДЗ по алгебре","Числовые ряды — практика",s1,t1,g4,"HOMEWORK","10"},
            
            {"assign-013","ЛР №3: Java","Реализовать паттерн Observer на Java",s6,t4,g4,"LABORATORY","15"},
            {"assign-014","SQL запросы","Составить SELECT с JOIN, GROUP BY, HAVING",s6,t4,g4,"HOMEWORK","10"},
            
            {"assign-015","English Homework","Write an essay about your favourite animal (100 words)",s7,t5,g1,"HOMEWORK","10"},
            
            {"assign-016","Лабораторная","Измерить силу Архимеда — отчёт",s5,t3,g2,"LABORATORY","15"}
        };

        for (String[] a : assignData) {
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_ASSIGNMENTS + " (id,title,description,subject_id,teacher_id,group_id,assigned_date,due_date,assignment_type,max_points) VALUES ('"
                + a[0]+"','"+a[1]+"','"+a[2]+"','"+a[3]+"','"+a[4]+"','"+a[5]+"',date('now','-3 day'),date('now','+2 day'),'"+a[6]+"',"+a[7]+")");
        }

        
        
        
        
        String[] statuses1 = {"SUBMITTED","SUBMITTED","NOT_STARTED","IN_PROGRESS","SUBMITTED","SUBMITTED","IN_PROGRESS","NOT_STARTED","SUBMITTED","SUBMITTED"};
        for (int sid = 1; sid <= 10; sid++) {
            String sId = "student-" + String.format("%03d", sid);
            String st = statuses1[sid-1];
            String sub = "SUBMITTED".equals(st) ? "datetime('now','-1 day')" : "NULL";
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_COMPLETIONS + " (id,assignment_id,student_id,status,submitted_at) VALUES ('comp-"+String.format("%03d",attCounter++)+"','assign-001','"+sId+"','"+st+"',"+sub+")");
        }
        
        String[] statuses2 = {"SUBMITTED","IN_PROGRESS","SUBMITTED","NOT_STARTED","SUBMITTED","SUBMITTED","NOT_STARTED","IN_PROGRESS","SUBMITTED","SUBMITTED"};
        for (int sid = 1; sid <= 10; sid++) {
            String sId = "student-" + String.format("%03d", sid);
            String st = statuses2[sid-1];
            String sub = "SUBMITTED".equals(st) ? "datetime('now')" : "NULL";
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_COMPLETIONS + " (id,assignment_id,student_id,status,submitted_at) VALUES ('comp-"+String.format("%03d",attCounter++)+"','assign-002','"+sId+"','"+st+"',"+sub+")");
        }
        
        String[] statuses5 = {"IN_PROGRESS","SUBMITTED","NOT_STARTED","IN_PROGRESS","SUBMITTED","SUBMITTED","NOT_STARTED","NOT_STARTED","IN_PROGRESS","SUBMITTED"};
        for (int sid = 1; sid <= 10; sid++) {
            String sId = "student-" + String.format("%03d", sid);
            String st = statuses5[sid-1];
            String sub = "SUBMITTED".equals(st) ? "datetime('now','-2 hour')" : "NULL";
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_COMPLETIONS + " (id,assignment_id,student_id,status,submitted_at) VALUES ('comp-"+String.format("%03d",attCounter++)+"','assign-005','"+sId+"','"+st+"',"+sub+")");
        }

        
        
        
        String[][] notifData = {
            
            {"student-001","Новая оценка","Алгебра: 5 (Отлично)","NEW_GRADE"},
            {"student-001","Изменение расписания","Завтра вместо Физики — Алгебра (к.201)","SCHEDULE_CHANGE"},
            {"student-001","Новое задание","ДЗ №2 по алгебре — срок сдачи пятница","NEW_HOMEWORK"},
            {"student-001","Напоминание","Завтра контрольная по алгебре!","MESSAGE"},
            {"student-002","Новая оценка","Алгебра: 4 (Хорошо)","NEW_GRADE"},
            {"student-003","Пропуск занятия","Отмечено отсутствие на уроке алгебры","MESSAGE"},
            {"student-004","Новая оценка","Алгебра: 5 (Контрольная работа)","NEW_GRADE"},
            {"student-005","ДЗ проверено","ДЗ №1 — 10/10 баллов. Отлично!","NEW_GRADE"},
            {"student-006","Новое задание","Проект по математике — срок в пятницу","NEW_HOMEWORK"},
            {"student-007","Новая оценка","Английский: 4 (Хорошо)","NEW_GRADE"},
            {"student-008","Новое объявление","Сбор макулатуры в пятницу","MESSAGE"},
            {"student-009","Изменение расписания","Урок физкультуры перенесён в спортзал","SCHEDULE_CHANGE"},
            {"student-010","Напоминание","Не забудьте сдать проект по математике","NEW_HOMEWORK"},
            
            {"student-011","Новая оценка","Алгебра: 4","NEW_GRADE"},
            {"student-011","Расписание изменено","Завтра вместо Истории — Алгебра (к.202)","SCHEDULE_CHANGE"},
            {"student-012","Новая оценка","Алгебра: 5","NEW_GRADE"},
            {"student-012","ДЗ проверено","Векторный практикум — 9/10 баллов","NEW_GRADE"},
            {"student-013","Пропуск занятия","Отмечено отсутствие на уроке алгебры","MESSAGE"},
            {"student-014","Новая оценка","Алгебра: 3","NEW_GRADE"},
            {"student-015","Задание на завтра","Подготовить доклад по истории","NEW_HOMEWORK"},
            {"student-016","Новая оценка","Алгебра: 5 (Контрольная)","NEW_GRADE"},
            {"student-017","Напоминание","Завтра сдаём лабораторную по физике","MESSAGE"},
            {"student-018","Пропуск занятия","Пропущено 2 урока подряд. Уважительная причина?","MESSAGE"},
            
            {"student-019","Новая оценка","Алгебра: 5 (Контрольная)","NEW_GRADE"},
            {"student-019","Олимпиада","Поздравляем с победой в олимпиаде по математике!","MESSAGE"},
            {"student-020","Новая оценка","Физика: 4","NEW_GRADE"},
            {"student-021","Новое задание","Подготовка к ЕГЭ — вариант 6","NEW_HOMEWORK"},
            {"student-022","Пропуск занятия","Пропущен урок алгебры. Нужна справка.","MESSAGE"},
            {"student-023","Новая оценка","Физика: 5","NEW_GRADE"},
            {"student-024","Напоминание","Консультация перед ЕГЭ в пятницу в 15:00","MESSAGE"},
            {"student-025","Новая оценка","История: 4","NEW_GRADE"},
            {"student-026","Новая оценка","Алгебра: 5","NEW_GRADE"},
            
            {"student-027","Новая оценка","Информатика: 5. Отличный код!","NEW_GRADE"},
            {"student-028","Новая оценка","Алгебра: 3","NEW_GRADE"},
            {"student-029","Пропуск занятия","Отмечено отсутствие","MESSAGE"},
            {"student-030","Новая оценка","Алгебра: 4","NEW_GRADE"},
            {"student-031","Напоминание","Завтра лабораторная по физике","MESSAGE"},
            {"student-032","Новая оценка","Информатика: 5","NEW_GRADE"},
            {"student-033","Новое задание","ЛР №3 по Java — паттерн Observer","NEW_HOMEWORK"},
            {"student-034","Изменение расписания","ОБЖ перенесено на четверг","SCHEDULE_CHANGE"},
            {"student-035","Пропуск занятия","Болеет 3-й день. Нужна справка.","MESSAGE"},
            {"student-036","Новая оценка","Алгебра: 4","NEW_GRADE"}
        };
        int notifCount = 0;
        for (String[] n : notifData) {
            db.execSQL("INSERT OR IGNORE INTO " + TABLE_NOTIFICATIONS + " (id,user_id,title,message,notification_type,is_read,created_at) VALUES ('notif-"
                +n[0].replace("student-","")+"-"+java.util.UUID.randomUUID().toString().substring(0,6)+"','"+n[0]+"','"+n[1]+"','"+n[2]+"','"+n[3]+"',0,datetime('now','-1 hour'))");
            notifCount++;
        }
        Log.d("NOTIF_DEBUG", "Seeded " + notifCount + " notifications in seedDatabase");

        
        
        
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_ANNOUNCEMENTS + " (id,title,content,author_id,priority,is_published,is_pinned,created_at) VALUES ('ann-001','Сбор макулатуры','Просим всех студентов принести макулатуру в холл корпуса А в пятницу с 10:00 до 16:00. Собранные средства пойдут на нужды школы.','"+t8+"','NORMAL',1,0,datetime('now'))");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_ANNOUNCEMENTS + " (id,title,content,author_id,priority,is_published,is_pinned,created_at) VALUES ('ann-002','Подготовка к экзаменам','График консультаций перед экзаменами опубликован на стенде в холле. Обратите внимание — консультации начнутся со следующей недели.','"+t2+"','IMPORTANT',1,1,datetime('now','-1 day'))");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_ANNOUNCEMENTS + " (id,title,content,author_id,priority,is_published,is_pinned,created_at) VALUES ('ann-003','Итоги олимпиады по математике','Поздравляем победителей школьного этапа! 1 место — Воробьёв К. (11А), 2 место — Кузнецов Д. (7А), 3 место — Титов А. (9Б). Молодцы!','"+t1+"','NORMAL',1,0,datetime('now','-5 day'))");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_ANNOUNCEMENTS + " (id,title,content,author_id,priority,is_published,is_pinned,created_at) VALUES ('ann-004','Изменение в расписании звонков','С понедельника первая смена начинается в 08:00 (на 30 минут раньше). Актуальное расписание — на сайте школы.','"+ta+"','URGENT',1,1,datetime('now','-3 day'))");
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_ANNOUNCEMENTS + " (id,title,content,author_id,priority,is_published,is_pinned,created_at) VALUES ('ann-005','Родительское собрание','Родительское собрание для 9-х и 11-х классов состоится в субботу в 12:00 в актовом зале. Явка обязательна.','"+t7+"','IMPORTANT',1,0,datetime('now','-7 day'))");
    }


    

    public long insertUser(User user, String role) {
        String userId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_USER_ID, userId);
        values.put(COLUMN_EMAIL, user.getEmail());
        values.put(COLUMN_PASSWORD_HASH, PasswordHasher.hashIfNeeded(user.getPasswordHash()));
        values.put(COLUMN_FIRST_NAME, user.getFirstName());
        values.put(COLUMN_LAST_NAME, user.getLastName());
        values.put(COLUMN_PATRONYMIC, user.getPatronymic());
        values.put(COLUMN_PHONE, user.getPhoneNumber());
        values.put(COLUMN_ROLE, role);
        values.put(COLUMN_IS_ACTIVE, user.isActive() ? 1 : 0);
        
        SQLiteDatabase db = getWritableDatabase();
        long result = db.insert(TABLE_USERS, null, values);
        
        
        if (result != -1) {
            createUserSettings(userId);
        }
        return result;
    }

    private void createUserSettings(String userId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_USER_ID, userId);
        db.insert(TABLE_USER_SETTINGS, null, values);
    }

    public User findUserByEmail(String email) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_USERS, null, 
                COLUMN_EMAIL + " = ?", new String[]{email}, 
                null, null, null);
        
        User user = null;
        if (cursor.moveToFirst()) {
            user = cursorToUser(cursor);
        }
        cursor.close();
        return user;
    }

    @Nullable
    public User authenticateUser(String email, String plainPassword) {
        User user = findUserByEmail(email);
        if (user == null || !PasswordHasher.verify(plainPassword, user.getPasswordHash())) {
            return null;
        }
        updateUserLastLogin(user.getId().toString());
        return user;
    }

    @Nullable
    public String findUserRoleByUserId(String userId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_USERS, new String[]{COLUMN_ROLE},
                COLUMN_USER_ID + " = ?", new String[]{userId},
                null, null, null);
        String role = null;
        if (cursor.moveToFirst()) {
            role = cursor.getString(0);
        }
        cursor.close();
        return role;
    }

    public User findUserById(String userId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_USERS, null, 
                COLUMN_USER_ID + " = ?", new String[]{userId}, 
                null, null, null);
        
        User user = null;
        if (cursor.moveToFirst()) {
            user = cursorToUser(cursor);
        }
        cursor.close();
        return user;
    }

    private User cursorToUser(Cursor cursor) {
        String role = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ROLE));
        User user;
        if ("TEACHER".equals(role)) {
            user = new Teacher();
        } else if ("STUDENT".equals(role)) {
            user = new Student();
        } else {
            user = new User() {
                @Override
                public UserRole getRole() {
                    return UserRole.ADMIN;
                }
            };
        }
        user.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_USER_ID))));
        user.setEmail(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EMAIL)));
        user.setPasswordHash(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PASSWORD_HASH)));
        user.setFirstName(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_FIRST_NAME)));
        user.setLastName(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_LAST_NAME)));
        user.setPatronymic(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PATRONYMIC)));
        user.setPhoneNumber(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PHONE)));
        user.setActive(cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_IS_ACTIVE)) == 1);
        user.setAvatarUrl(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_AVATAR)));
        return user;
    }

    public boolean updateUserAvatar(String userId, String avatarPath) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_AVATAR, avatarPath);
        return db.update(TABLE_USERS, values, COLUMN_USER_ID + " = ?", new String[]{userId}) > 0;
    }

    
    private void pushUserUpdateIfPossible(String userId) {
        if (context == null) return;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_USERS, new String[]{
                            COLUMN_EMAIL, COLUMN_PASSWORD_HASH, COLUMN_FIRST_NAME, COLUMN_LAST_NAME,
                            COLUMN_PATRONYMIC, COLUMN_PHONE, COLUMN_ROLE, COLUMN_AVATAR},
                    COLUMN_USER_ID + " = ?", new String[]{userId}, null, null, null);
            if (!c.moveToFirst()) return;
            Map<String, Object> body = new HashMap<>();
            body.put("email", c.getString(0));
            body.put("passwordHash", c.getString(1));
            body.put("firstName", c.getString(2));
            body.put("lastName", c.getString(3));
            body.put("patronymic", c.getString(4));
            body.put("phoneNumber", c.getString(5));
            body.put("role", c.getString(6));
            body.put("avatarUrl", c.getString(7));
            ServerSyncManager.userUpdate(context, userId, body);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    public boolean updateUserPassword(String userId, String newPassword) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_PASSWORD_HASH, PasswordHasher.hashIfNeeded(newPassword));
        int rows = db.update(TABLE_USERS, values, COLUMN_USER_ID + " = ?", new String[]{userId});
        if (rows > 0 && context != null) {
            pushUserUpdateIfPossible(userId);
        }
        return rows > 0;
    }

    
    public boolean updateUserProfile(String userId, String firstName, String lastName,
                                     String email, String newPassword) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        if (firstName != null && !firstName.isEmpty()) values.put(COLUMN_FIRST_NAME, firstName);
        if (lastName != null && !lastName.isEmpty()) values.put(COLUMN_LAST_NAME, lastName);
        if (email != null && !email.isEmpty()) values.put(COLUMN_EMAIL, email);
        if (newPassword != null && !newPassword.isEmpty()) {
            values.put(COLUMN_PASSWORD_HASH, PasswordHasher.hashIfNeeded(newPassword));
        }
        if (values.size() == 0) return false;
        int rows = db.update(TABLE_USERS, values, COLUMN_USER_ID + " = ?", new String[]{userId});
        if (rows > 0 && context != null) {
            pushUserUpdateIfPossible(userId);
        }
        return rows > 0;
    }

    public boolean updateUserLastLogin(String userId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_LAST_LOGIN, nowISO());
        int rows = db.update(TABLE_USERS, values, COLUMN_USER_ID + " = ?", new String[]{userId});
        return rows > 0;
    }

    

    public long insertStudent(Student student, String userId, String groupId) {
        String studentId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_STUDENT_ID, studentId);
        values.put(COLUMN_USER_ID_FK, userId);
        values.put(COLUMN_STUDENT_GROUP_ID, groupId);
        values.put(COLUMN_ENROLLMENT_DATE, student.getEnrollmentDate() != null ? 
                student.getEnrollmentDate().toString() : null);
        values.put(COLUMN_STUDENT_NUMBER, student.getStudentIdNumber());
        
        SQLiteDatabase db = getWritableDatabase();
        return db.insert(TABLE_STUDENTS, null, values);
    }

    public Student findStudentByUserId(String userId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_STUDENTS, null, 
                COLUMN_USER_ID_FK + " = ?", new String[]{userId}, 
                null, null, null);
        
        Student student = null;
        if (cursor.moveToFirst()) {
            student = cursorToStudent(cursor);
        }
        cursor.close();
        return student;
    }

    private Student cursorToStudent(Cursor cursor) {
        Student student = new Student();
        student.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_STUDENT_ID))));
        String groupIdStr = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_STUDENT_GROUP_ID));
        if (groupIdStr != null) {
            StudentGroup group = new StudentGroup();
            group.setId(safeUUID(groupIdStr));
            student.setGroup(group);
        }
        String dateStr = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ENROLLMENT_DATE));
        if (dateStr != null) {
            student.setEnrollmentDate(java.time.LocalDate.parse(dateStr));
        }
        student.setStudentIdNumber(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_STUDENT_NUMBER)));
        return student;
    }

    public List<Student> findStudentsByGroupId(String groupId) {
        List<Student> students = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_STUDENTS, null, 
                COLUMN_STUDENT_GROUP_ID + " = ?", new String[]{groupId}, 
                null, null, null);
        
        while (cursor.moveToNext()) {
            students.add(cursorToStudent(cursor));
        }
        cursor.close();
        return students;
    }

    

    public long insertTeacher(Teacher teacher, String userId) {
        String teacherId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_TEACHER_ID, teacherId);
        values.put(COLUMN_USER_ID_FK, userId);
        values.put(COLUMN_EMPLOYEE_ID, teacher.getEmployeeId());
        values.put(COLUMN_DEPARTMENT, teacher.getDepartment());
        
        SQLiteDatabase db = getWritableDatabase();
        return db.insert(TABLE_TEACHERS, null, values);
    }

    public Teacher findTeacherByUserId(String userId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_TEACHERS, null, 
                COLUMN_USER_ID_FK + " = ?", new String[]{userId}, 
                null, null, null);
        
        Teacher teacher = null;
        if (cursor.moveToFirst()) {
            teacher = cursorToTeacher(cursor);
        }
        cursor.close();
        return teacher;
    }

    private Teacher cursorToTeacher(Cursor cursor) {
        Teacher teacher = new Teacher();
        teacher.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TEACHER_ID))));
        teacher.setEmployeeId(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EMPLOYEE_ID)));
        teacher.setDepartment(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_DEPARTMENT)));
        return teacher;
    }

    

    public long insertGrade(Grade grade) {
        String gradeId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_GRADE_ID, gradeId);
        values.put(COLUMN_GRADE_STUDENT_ID, grade.getStudent().getId().toString());
        values.put(COLUMN_GRADE_SUBJECT_ID, grade.getSubject().getId().toString());
        values.put(COLUMN_GRADE_TEACHER_ID, grade.getTeacher().getId().toString());
        values.put(COLUMN_GRADE_VALUE, grade.getValue());
        values.put(COLUMN_GRADE_TYPE, grade.getType().name());
        values.put(COLUMN_GRADE_COMMENT, grade.getComment());
        values.put(COLUMN_GRADE_LESSON_ID, grade.getLessonId() != null ? grade.getLessonId().toString() : null);
        values.put(COLUMN_GRADE_WEIGHT, grade.getWeight() != null ? grade.getWeight() : 1);
        
        SQLiteDatabase db = getWritableDatabase();
        return db.insert(TABLE_GRADES, null, values);
    }

    public List<Grade> findAllGrades() {
        List<Grade> grades = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_GRADES, null, null, null, null, null, COLUMN_GRADE_CREATED + " DESC");
        
        while (cursor.moveToNext()) {
            grades.add(cursorToGrade(cursor));
        }
        cursor.close();
        return grades;
    }

    public List<Grade> findGradesByStudentId(String studentId) {
        List<Grade> grades = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_GRADES, null, 
                COLUMN_GRADE_STUDENT_ID + " = ?", new String[]{studentId}, 
                null, null, COLUMN_GRADE_CREATED + " DESC");
        
        while (cursor.moveToNext()) {
            grades.add(cursorToGrade(cursor));
        }
        cursor.close();
        return grades;
    }

    public List<Grade> findGradesByStudentAndSubject(String studentId, String subjectId) {
        List<Grade> grades = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_GRADES, null, 
                COLUMN_GRADE_STUDENT_ID + " = ? AND " + COLUMN_GRADE_SUBJECT_ID + " = ?", 
                new String[]{studentId, subjectId}, 
                null, null, COLUMN_GRADE_CREATED + " DESC");
        
        while (cursor.moveToNext()) {
            grades.add(cursorToGrade(cursor));
        }
        cursor.close();
        return grades;
    }

    private Grade cursorToGrade(Cursor cursor) {
        Grade grade = new Grade();
        grade.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_GRADE_ID))));
        grade.setValue(cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_GRADE_VALUE)));
        String typeStr = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_GRADE_TYPE));
        try {
            grade.setType(Grade.GradeType.valueOf(typeStr));
        } catch (IllegalArgumentException e) {
            grade.setType(Grade.GradeType.CURRENT);
        }
        grade.setComment(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_GRADE_COMMENT)));
        String dateStr = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_GRADE_CREATED));
        if (dateStr != null) {
            grade.setCreatedAt(java.time.LocalDateTime.parse(dateStr));
        }
        
        int updatedByCol = cursor.getColumnIndex(COLUMN_GRADE_UPDATED_BY);
        if (updatedByCol != -1 && !cursor.isNull(updatedByCol)) {
            Teacher updatedBy = new Teacher();
            updatedBy.setId(safeUUID(cursor.getString(updatedByCol)));
            grade.setUpdatedBy(updatedBy);
        }
        
        int weightCol = cursor.getColumnIndex(COLUMN_GRADE_WEIGHT);
        if (weightCol != -1 && !cursor.isNull(weightCol)) {
            grade.setWeight(cursor.getInt(weightCol));
        } else {
            grade.setWeight(1); 
        }
        
        return grade;
    }

    public boolean updateGrade(String gradeId, Integer newValue, String comment, String updatedByTeacherId, Integer weight) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_GRADE_VALUE, newValue);
        values.put(COLUMN_GRADE_COMMENT, comment);
        if (weight != null) {
            values.put(COLUMN_GRADE_WEIGHT, weight);
        }
        if (updatedByTeacherId != null) {
            values.put(COLUMN_GRADE_UPDATED_BY, updatedByTeacherId);
        }
        int rows = db.update(TABLE_GRADES, values, COLUMN_GRADE_ID + " = ?", new String[]{gradeId});
        return rows > 0;
    }

    

    public long insertAttendance(Attendance attendance) {
        String attendanceId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_ATTENDANCE_ID, attendanceId);
        values.put(COLUMN_ATTENDANCE_STUDENT_ID, attendance.getStudent().getId().toString());
        values.put(COLUMN_ATTENDANCE_LESSON_ID, attendance.getLessonId() != null ? 
                attendance.getLessonId().toString() : null);
        values.put(COLUMN_ATTENDANCE_DATE, attendance.getDate().toString());
        values.put(COLUMN_ATTENDANCE_STATUS, attendance.getStatus().name());
        values.put(COLUMN_ATTENDANCE_COMMENT, attendance.getComment());
        values.put(COLUMN_ATTENDANCE_MARKED_BY, attendance.getMarkedBy() != null ? 
                attendance.getMarkedBy().getId().toString() : null);
        
        SQLiteDatabase db = getWritableDatabase();
        return db.insert(TABLE_ATTENDANCE, null, values);
    }

    public List<Attendance> findAttendanceByStudentAndDateRange(String studentId, 
            java.time.LocalDate from, java.time.LocalDate to) {
        List<Attendance> attendanceList = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_ATTENDANCE, null, 
                COLUMN_ATTENDANCE_STUDENT_ID + " = ? AND " + COLUMN_ATTENDANCE_DATE + " BETWEEN ? AND ?", 
                new String[]{studentId, from.toString(), to.toString()}, 
                null, null, COLUMN_ATTENDANCE_DATE + " DESC");
        
        while (cursor.moveToNext()) {
            attendanceList.add(cursorToAttendance(cursor));
        }
        cursor.close();
        return attendanceList;
    }

    private Attendance cursorToAttendance(Cursor cursor) {
        Attendance attendance = new Attendance();
        attendance.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ATTENDANCE_ID))));
        attendance.setDate(java.time.LocalDate.parse(
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ATTENDANCE_DATE))));
        attendance.setStatus(Attendance.AttendanceStatus.valueOf(
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ATTENDANCE_STATUS))));
        attendance.setComment(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ATTENDANCE_COMMENT)));

        int markedByCol = cursor.getColumnIndex(COLUMN_ATTENDANCE_MARKED_BY);
        if (markedByCol != -1 && !cursor.isNull(markedByCol)) {
            Teacher markedBy = new Teacher();
            markedBy.setId(safeUUID(cursor.getString(markedByCol)));
            attendance.setMarkedBy(markedBy);
        }

        return attendance;
    }

    

    public long insertAssignment(Assignment assignment) {
        String assignmentId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_ASSIGNMENT_ID, assignmentId);
        values.put(COLUMN_ASSIGNMENT_TITLE, assignment.getTitle());
        values.put(COLUMN_ASSIGNMENT_DESC, assignment.getDescription());
        values.put(COLUMN_ASSIGNMENT_SUBJECT_ID, assignment.getSubject().getId().toString());
        values.put(COLUMN_ASSIGNMENT_TEACHER_ID, assignment.getTeacher().getId().toString());
        values.put(COLUMN_ASSIGNMENT_GROUP_ID, assignment.getGroup().getId().toString());
        values.put(COLUMN_ASSIGNED_DATE, assignment.getAssignedDate().toString());
        values.put(COLUMN_DUE_DATE, assignment.getDueDate() != null ? 
                assignment.getDueDate().toString() : null);
        values.put(COLUMN_ASSIGNMENT_TYPE, assignment.getType().name());
        values.put(COLUMN_ATTACHMENTS, assignment.getAttachments());
        values.put(COLUMN_MAX_POINTS, assignment.getMaxPoints());
        
        SQLiteDatabase db = getWritableDatabase();
        long result = db.insert(TABLE_ASSIGNMENTS, null, values);
        
        
        if (result != -1) {
            createHomeworkCompletions(assignmentId, assignment.getGroup().getId().toString());
        }
        return result;
    }

    private void createHomeworkCompletions(String assignmentId, String groupId) {
        SQLiteDatabase db = getWritableDatabase();
        List<Student> students = findStudentsByGroupId(groupId);
        for (Student student : students) {
            ContentValues values = new ContentValues();
            values.put(COLUMN_COMPLETION_ID, UUID.randomUUID().toString());
            values.put(COLUMN_COMPLETION_ASSIGNMENT_ID, assignmentId);
            values.put(COLUMN_COMPLETION_STUDENT_ID, student.getId().toString());
            values.put(COLUMN_COMPLETION_STATUS, "NOT_STARTED");
            db.insert(TABLE_COMPLETIONS, null, values);
        }
    }

    public List<Assignment> findAssignmentsByGroupId(String groupId) {
        List<Assignment> assignments = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_ASSIGNMENTS, null, 
                COLUMN_ASSIGNMENT_GROUP_ID + " = ?", new String[]{groupId}, 
                null, null, COLUMN_DUE_DATE + " ASC");
        
        while (cursor.moveToNext()) {
            assignments.add(cursorToAssignment(cursor));
        }
        cursor.close();
        return assignments;
    }

    private Assignment cursorToAssignment(Cursor cursor) {
        Assignment assignment = new Assignment();
        assignment.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ASSIGNMENT_ID))));
        assignment.setTitle(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ASSIGNMENT_TITLE)));
        assignment.setDescription(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ASSIGNMENT_DESC)));
        assignment.setAssignedDate(java.time.LocalDate.parse(
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ASSIGNED_DATE))));
        String dueDateStr = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_DUE_DATE));
        if (dueDateStr != null) {
            assignment.setDueDate(java.time.LocalDate.parse(dueDateStr));
        }
        assignment.setType(Assignment.AssignmentType.valueOf(
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ASSIGNMENT_TYPE))));
        return assignment;
    }

    

    public boolean updateHomeworkCompletion(String assignmentId, String studentId, 
            String status, String comment) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_COMPLETION_STATUS, status);
        values.put(COLUMN_STUDENT_COMMENT, comment);
        if ("COMPLETED".equals(status) || "SUBMITTED".equals(status)) {
            values.put(COLUMN_SUBMITTED_AT, nowISO());
        }
        int rows = db.update(TABLE_COMPLETIONS, values, 
                COLUMN_COMPLETION_ASSIGNMENT_ID + " = ? AND " + COLUMN_COMPLETION_STUDENT_ID + " = ?", 
                new String[]{assignmentId, studentId});
        if (rows > 0) {
            pushHomeworkCompletionIfPossible(assignmentId, studentId);
            return true;
        }
        
        String localId = UUID.randomUUID().toString();
        values.put(COLUMN_COMPLETION_ID, localId);
        values.put(COLUMN_COMPLETION_ASSIGNMENT_ID, assignmentId);
        values.put(COLUMN_COMPLETION_STUDENT_ID, studentId);
        long result = db.insertWithOnConflict(TABLE_COMPLETIONS, null, values,
                SQLiteDatabase.CONFLICT_REPLACE);
        if (result != -1) {
            pushHomeworkCompletionIfPossible(assignmentId, studentId);
            return true;
        }
        return false;
    }

    private void pushHomeworkCompletionIfPossible(String assignmentId, String studentId) {
        if (context == null) return;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_COMPLETIONS,
                    new String[]{COLUMN_COMPLETION_ID, COLUMN_COMPLETION_STATUS, COLUMN_STUDENT_COMMENT, COLUMN_SUBMITTED_AT, COLUMN_RECEIVED_POINTS, COLUMN_GRADED_AT},
                    COLUMN_COMPLETION_ASSIGNMENT_ID + " = ? AND " + COLUMN_COMPLETION_STUDENT_ID + " = ?",
                    new String[]{assignmentId, studentId},
                    null, null, null);
            if (!c.moveToFirst()) return;
            String completionId = c.getString(0);
            Map<String, Object> body = new HashMap<>();
            body.put("assignmentId", assignmentId);
            body.put("studentId", studentId);
            body.put("status", c.getString(1));
            body.put("studentComment", c.getString(2));
            body.put("submittedAt", c.getString(3));
            if (!c.isNull(4)) body.put("receivedPoints", c.getInt(4));
            body.put("gradedAt", c.getString(5));
            ServerSyncManager.homeworkCompletionUpdate(context, completionId, body);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    public HomeworkCompletion findCompletion(String assignmentId, String studentId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_COMPLETIONS, null, 
                COLUMN_COMPLETION_ASSIGNMENT_ID + " = ? AND " + COLUMN_COMPLETION_STUDENT_ID + " = ?", 
                new String[]{assignmentId, studentId}, 
                null, null, null);
        
        HomeworkCompletion completion = null;
        if (cursor.moveToFirst()) {
            completion = cursorToCompletion(cursor);
        }
        cursor.close();
        return completion;
    }

    private HomeworkCompletion cursorToCompletion(Cursor cursor) {
        HomeworkCompletion completion = new HomeworkCompletion();
        completion.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_COMPLETION_ID))));
        completion.setStatus(HomeworkCompletion.CompletionStatus.valueOf(
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_COMPLETION_STATUS))));
        completion.setStudentComment(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_STUDENT_COMMENT)));
        int idxPoints = cursor.getColumnIndexOrThrow(COLUMN_RECEIVED_POINTS);
        completion.setReceivedPoints(cursor.isNull(idxPoints) ? null : cursor.getInt(idxPoints));
        return completion;
    }

    

    public long insertNotification(String recipientId, String title, String message, String type) {
        String notifyUserId = resolveUserIdForStudent(recipientId);
        if (notifyUserId == null) notifyUserId = recipientId;

        if (!shouldSendNotification(notifyUserId, type)) {
            return -1;
        }
        
        String notificationId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_NOTIFICATION_ID, notificationId);
        values.put(COLUMN_NOTIFICATION_USER_ID, notifyUserId);
        values.put(COLUMN_NOTIFICATION_TITLE, title);
        values.put(COLUMN_NOTIFICATION_MESSAGE, message);
        values.put(COLUMN_NOTIFICATION_TYPE, type);
        values.put(COLUMN_IS_READ, 0);
        
        SQLiteDatabase db = getWritableDatabase();
        long res = db.insert(TABLE_NOTIFICATIONS, null, values);
        if (res != -1 && context != null) {
            Map<String, Object> body = new HashMap<>();
            Integer uid = safeApiInt(notifyUserId);
            if (uid != null) body.put("userId", uid);
            body.put("title", title);
            body.put("message", message);
            body.put("notificationType", type);
            body.put("isRead", 0);
            body.put("createdAt", nowISO());
            ServerSyncManager.notificationCreate(context, body);
        }
        return res;
    }

    private boolean shouldSendNotification(String userId, String type) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_USER_SETTINGS, null, 
                COLUMN_USER_ID + " = ?", new String[]{userId}, 
                null, null, null);
        
        boolean shouldSend = true;
        if (cursor.moveToFirst()) {
            switch (type) {
                case "NEW_GRADE":
                    shouldSend = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SETTING_NOTIFY_GRADES)) == 1;
                    break;
                case "SCHEDULE_CHANGE":
                    shouldSend = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SETTING_NOTIFY_SCHEDULE)) == 1;
                    break;
                case "NEW_HOMEWORK":
                case "HOMEWORK_DEADLINE":
                    shouldSend = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SETTING_NOTIFY_HOMEWORK)) == 1;
                    break;
                case "ANNOUNCEMENT":
                    shouldSend = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SETTING_NOTIFY_ANNOUNCE)) == 1;
                    break;
                default:
                    shouldSend = true;
                    break;
            }
        }
        cursor.close();
        return shouldSend;
    }

    public List<Notification> findUnreadNotifications(String userId) {
        List<Notification> notifications = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_NOTIFICATIONS, null, 
                COLUMN_NOTIFICATION_USER_ID + " = ? AND " + COLUMN_IS_READ + " = 0", 
                new String[]{userId}, 
                null, null, COLUMN_NOTIFICATION_CREATED + " DESC");
        
        while (cursor.moveToNext()) {
            notifications.add(cursorToNotification(cursor));
        }
        cursor.close();
        return notifications;
    }

    private Notification cursorToNotification(Cursor cursor) {
        Notification notification = new Notification();
        notification.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NOTIFICATION_ID))));
        notification.setTitle(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NOTIFICATION_TITLE)));
        notification.setMessage(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NOTIFICATION_MESSAGE)));
        notification.setType(Notification.NotificationType.valueOf(
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NOTIFICATION_TYPE))));
        notification.setRead(cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_IS_READ)) == 1);
        return notification;
    }

    public boolean markNotificationAsRead(String notificationId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_IS_READ, 1);
        values.put(COLUMN_READ_AT, nowISO());
        int rows = db.update(TABLE_NOTIFICATIONS, values, 
                COLUMN_NOTIFICATION_ID + " = ?", new String[]{notificationId});
        if (rows > 0 && context != null) {
            pushNotificationReadIfPossible(notificationId);
        }
        return rows > 0;
    }

    
    private void pushNotificationReadIfPossible(String notificationId) {
        if (context == null) return;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_NOTIFICATIONS, new String[]{
                            COLUMN_NOTIFICATION_USER_ID, COLUMN_NOTIFICATION_TITLE,
                            COLUMN_NOTIFICATION_MESSAGE, COLUMN_NOTIFICATION_TYPE,
                            COLUMN_NOTIFICATION_CREATED, COLUMN_ACTION_URL},
                    COLUMN_NOTIFICATION_ID + " = ?", new String[]{notificationId},
                    null, null, null);
            if (!c.moveToFirst()) return;
            Map<String, Object> body = new HashMap<>();
            body.put("userId", safeApiInt(c.getString(0)));
            body.put("title", c.getString(1));
            body.put("message", c.getString(2));
            body.put("notificationType", c.getString(3));
            body.put("isRead", true);
            body.put("createdAt", toIsoDateTime(c.getString(4)));
            body.put("readAt", nowISO());
            body.put("actionUrl", c.getString(5));
            ServerSyncManager.notificationUpdate(context, notificationId, body);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    
    private String toIsoDateTime(String value) {
        if (value == null || value.isEmpty()) return null;
        String v = value.trim();
        if (v.length() >= 19 && v.charAt(10) == ' ') {
            v = v.substring(0, 10) + "T" + v.substring(11, 19);
        } else if (v.length() == 10) {
            v = v + "T00:00:00";
        }
        return v;
    }

    

    public long insertAnnouncement(Announcement announcement) {
        String announcementId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_ANNOUNCEMENT_ID, announcementId);
        values.put(COLUMN_ANNOUNCEMENT_TITLE, announcement.getTitle());
        values.put(COLUMN_ANNOUNCEMENT_CONTENT, announcement.getContent());
        values.put(COLUMN_AUTHOR_ID, announcement.getAuthor().getId().toString());
        values.put(COLUMN_TARGET_GROUP_ID, announcement.getTargetGroup() != null ? 
                announcement.getTargetGroup().getId().toString() : null);
        values.put(COLUMN_PRIORITY, announcement.getPriority().name());
        values.put(COLUMN_IS_PUBLISHED, announcement.isPublished() ? 1 : 0);
        values.put(COLUMN_IS_PINNED, announcement.isPinned() ? 1 : 0);
        values.put(COLUMN_ATTACHMENTS, announcement.getAttachmentUrls() != null ? 
                String.join(",", announcement.getAttachmentUrls()) : null);
        
        SQLiteDatabase db = getWritableDatabase();
        return db.insert(TABLE_ANNOUNCEMENTS, null, values);
    }

    public List<Announcement> findAllAnnouncements() {
        List<Announcement> announcements = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_ANNOUNCEMENTS, null, null, null, null, null, COLUMN_CREATED_AT + " DESC");
        
        while (cursor.moveToNext()) {
            announcements.add(cursorToAnnouncement(cursor));
        }
        cursor.close();
        return announcements;
    }

    public List<Announcement> findActiveAnnouncementsByGroupId(String groupId) {
        List<Announcement> announcements = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_ANNOUNCEMENTS, null, 
                "(" + COLUMN_TARGET_GROUP_ID + " = ? OR " + COLUMN_TARGET_GROUP_ID + " IS NULL) AND " +
                COLUMN_IS_PUBLISHED + " = 1 AND (" + COLUMN_EXPIRES_AT + " IS NULL OR " + 
                COLUMN_EXPIRES_AT + " > datetime('now'))", 
                new String[]{groupId}, 
                null, null, COLUMN_IS_PINNED + " DESC, " + COLUMN_PRIORITY + " DESC, " + COLUMN_CREATED_AT + " DESC");
        
        while (cursor.moveToNext()) {
            announcements.add(cursorToAnnouncement(cursor));
        }
        cursor.close();
        return announcements;
    }

    private Announcement cursorToAnnouncement(Cursor cursor) {
        Announcement announcement = new Announcement();
        announcement.setId(safeUUID(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ANNOUNCEMENT_ID))));
        announcement.setTitle(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ANNOUNCEMENT_TITLE)));
        announcement.setContent(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ANNOUNCEMENT_CONTENT)));

        int priorityIdx = cursor.getColumnIndexOrThrow(COLUMN_PRIORITY);
        if (!cursor.isNull(priorityIdx)) {
            announcement.setPriority(Announcement.AnnouncementPriority.valueOf(cursor.getString(priorityIdx)));
        }

        announcement.setPublished(cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_IS_PUBLISHED)) == 1);
        announcement.setPinned(cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_IS_PINNED)) == 1);

        int createdAtIdx = cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT);
        if (!cursor.isNull(createdAtIdx)) {
            try {
                announcement.setCreatedAt(LocalDateTime.parse(
                        cursor.getString(createdAtIdx).replace(" ", "T"),
                        DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            } catch (Exception ignored) {}
        }

        return announcement;
    }

    public boolean markAnnouncementAsRead(String announcementId, String studentId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_ANNOUNCEMENT_READ_ANN_ID, announcementId);
        values.put(COLUMN_ANNOUNCEMENT_READ_STUDENT_ID, studentId);
        values.put(COLUMN_ANNOUNCEMENT_READ_AT, nowISO());
        
        long result = db.insertWithOnConflict(TABLE_ANNOUNCEMENT_READS, null, values, 
                SQLiteDatabase.CONFLICT_IGNORE);
        if (result != -1 && context != null) {
            Map<String, Object> body = new HashMap<>();
            body.put("announcementId", safeApiInt(announcementId));
            body.put("studentId", safeApiInt(studentId));
            body.put("readAt", nowISO());
            ServerSyncManager.announcementReadCreate(context, body);
        }
        return result != -1;
    }

    public boolean isAnnouncementRead(String announcementId, String studentId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_ANNOUNCEMENT_READS, null, 
                COLUMN_ANNOUNCEMENT_READ_ANN_ID + " = ? AND " + COLUMN_ANNOUNCEMENT_READ_STUDENT_ID + " = ?", 
                new String[]{announcementId, studentId}, 
                null, null, null);
        
        boolean isRead = cursor.getCount() > 0;
        cursor.close();
        return isRead;
    }

    

    public boolean updateNotificationSetting(String userId, String settingKey, boolean enabled) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        
        switch (settingKey) {
            case "newGrades":
                values.put(COLUMN_SETTING_NOTIFY_GRADES, enabled ? 1 : 0);
                break;
            case "scheduleChanges":
                values.put(COLUMN_SETTING_NOTIFY_SCHEDULE, enabled ? 1 : 0);
                break;
            case "homework":
                values.put(COLUMN_SETTING_NOTIFY_HOMEWORK, enabled ? 1 : 0);
                break;
            case "announcements":
                values.put(COLUMN_SETTING_NOTIFY_ANNOUNCE, enabled ? 1 : 0);
                break;
            default:
                return false;
        }
        
        int rows = db.update(TABLE_USER_SETTINGS, values, 
                COLUMN_USER_ID + " = ?", new String[]{userId});
        if (rows > 0 && context != null) {
            pushUserSettingsIfPossible(userId);
        }
        return rows > 0;
    }

    
    private void pushUserSettingsIfPossible(String userId) {
        if (context == null) return;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_USER_SETTINGS, new String[]{
                            COLUMN_SETTING_NOTIFY_GRADES, COLUMN_SETTING_NOTIFY_SCHEDULE,
                            COLUMN_SETTING_NOTIFY_HOMEWORK, COLUMN_SETTING_NOTIFY_ANNOUNCE,
                            COLUMN_SETTING_THEME, COLUMN_SETTING_LANGUAGE},
                    COLUMN_USER_ID + " = ?", new String[]{userId}, null, null, null);
            if (!c.moveToFirst()) return;
            Map<String, Object> body = new HashMap<>();
            Integer uid = safeApiInt(userId);
            if (uid != null) body.put("userId", uid);
            body.put("notifyNewGrades", c.getInt(0) == 1);
            body.put("notifyScheduleChanges", c.getInt(1) == 1);
            body.put("notifyHomework", c.getInt(2) == 1);
            body.put("notifyAnnouncements", c.getInt(3) == 1);
            body.put("theme", c.getString(4));
            body.put("language", c.getString(5));
            ServerSyncManager.userSettingsUpdate(context, userId, body);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    public HashMap<String, Boolean> getNotificationSettings(String userId) {
        HashMap<String, Boolean> settings = new HashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_USER_SETTINGS, null, 
                COLUMN_USER_ID + " = ?", new String[]{userId}, 
                null, null, null);
        
        if (cursor.moveToFirst()) {
            settings.put("newGrades", cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SETTING_NOTIFY_GRADES)) == 1);
            settings.put("scheduleChanges", cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SETTING_NOTIFY_SCHEDULE)) == 1);
            settings.put("homework", cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SETTING_NOTIFY_HOMEWORK)) == 1);
            settings.put("announcements", cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SETTING_NOTIFY_ANNOUNCE)) == 1);
        }
        cursor.close();
        return settings;
    }

    

    private java.util.UUID safeUUID(String id) {
        try {
            return java.util.UUID.fromString(id);
        } catch (Exception e) {
            return java.util.UUID.nameUUIDFromBytes(id.getBytes());
        }
    }

    private String nowISO() {
        return LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    public void closeDatabase() {
        this.close();
    }

    public void clearAllData() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("DELETE FROM " + TABLE_ANNOUNCEMENT_READS);
            db.execSQL("DELETE FROM " + TABLE_USER_SETTINGS);
            db.execSQL("DELETE FROM " + TABLE_COMPLETIONS);
            db.execSQL("DELETE FROM " + TABLE_ASSIGNMENTS);
            db.execSQL("DELETE FROM " + TABLE_NOTIFICATIONS);
            db.execSQL("DELETE FROM " + TABLE_ANNOUNCEMENTS);
            db.execSQL("DELETE FROM " + TABLE_ATTENDANCE);
            db.execSQL("DELETE FROM " + TABLE_GRADES);
            db.execSQL("DELETE FROM " + TABLE_LESSONS);
            db.execSQL("DELETE FROM " + TABLE_STUDENTS);
            db.execSQL("DELETE FROM " + TABLE_TEACHERS);
            db.execSQL("DELETE FROM " + TABLE_GROUPS);
            db.execSQL("DELETE FROM " + TABLE_SUBJECTS);
            db.execSQL("DELETE FROM " + TABLE_USERS);
            
            db.execSQL("DELETE FROM " + TABLE_SYNC_QUEUE);
            db.execSQL("DELETE FROM " + TABLE_ID_MAP);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    

    
    public Cursor findLessonsForGroupRaw(String groupId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id, l.day_of_week, l.start_time, l.end_time, l.classroom, l.lesson_type, "
                   + "s.name AS subject_name, "
                   + "u.last_name || ' ' || SUBSTR(u.first_name,1,1) || '.' || COALESCE(SUBSTR(u.patronymic,1,1) || '.','') AS teacher_name "
                   + "FROM " + TABLE_LESSONS + " l "
                   + "JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                   + "JOIN " + TABLE_TEACHERS + " t ON l.teacher_id = t.id "
                   + "JOIN " + TABLE_USERS + " u ON t.user_id = u.id "
                   + "WHERE l.group_id = ? "
                   + "ORDER BY l.day_of_week, l.start_time";
        return db.rawQuery(sql, new String[]{groupId});
    }

    

    
    public Cursor findScheduleForGroupDayRaw(String groupId, int dayOfWeek) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id AS _id, l.start_time, l.end_time, l.classroom, l.lesson_type, "
                + "'lesson' AS item_type, "
                + "s.id AS subject_id, "
                + "s.name AS subject_name, "
                + "u.last_name || ' ' || SUBSTR(u.first_name,1,1) || '.' || COALESCE(SUBSTR(u.patronymic,1,1) || '.','') AS teacher_name, "
                + "'' AS label "
                + "FROM " + TABLE_LESSONS + " l "
                + "JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                + "JOIN " + TABLE_TEACHERS + " t ON l.teacher_id = t.id "
                + "JOIN " + TABLE_USERS + " u ON t.user_id = u.id "
                + "WHERE l.group_id = ? AND l.day_of_week = ? "
                + "UNION ALL "
                + "SELECT b.id AS _id, b.start_time, b.end_time, '' AS classroom, '' AS lesson_type, "
                + "'break' AS item_type, "
                + "'' AS subject_id, '' AS subject_name, '' AS teacher_name, b.label "
                + "FROM " + TABLE_BREAKS + " b "
                + "WHERE (b.group_id = ? OR b.group_id IS NULL) AND (b.day_of_week = ? OR b.day_of_week IS NULL) "
                + "ORDER BY start_time";
        return db.rawQuery(sql, new String[]{groupId, String.valueOf(dayOfWeek), groupId, String.valueOf(dayOfWeek)});
    }

    

    
    public Cursor findAllNotificationsForUserRaw(String userId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT id, title, message, notification_type, is_read, created_at "
                   + "FROM " + TABLE_NOTIFICATIONS
                   + " WHERE user_id = ? ORDER BY created_at DESC";
        Cursor cursor = db.rawQuery(sql, new String[]{userId});
        Log.d("NOTIF_DEBUG", "findAllNotificationsForUserRaw(" + userId + ") returned " + cursor.getCount() + " rows");
        if (cursor.getCount() == 0) {
            
            Cursor all = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_NOTIFICATIONS, null);
            all.moveToFirst();
            Log.d("NOTIF_DEBUG", "Total notifications in DB: " + all.getInt(0));
            all.close();
        }
        return cursor;
    }

    

    
    public Cursor findAttendanceForStudentRaw(String studentId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.date, a.status, a.comment, "
                   + "s.name AS subject_name, a.lesson_id, "
                   + "l.start_time AS start_time, l.end_time AS end_time "
                   + "FROM " + TABLE_ATTENDANCE + " a "
                   + "LEFT JOIN " + TABLE_LESSONS + " l ON a.lesson_id = l.id "
                   + "LEFT JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                   + "WHERE a.student_id = ? "
                   + "ORDER BY a.date DESC, a.id";
        return db.rawQuery(sql, new String[]{studentId});
    }

    

    
    public Cursor findAssignmentsForStudentRaw(String studentId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.title, a.description, a.due_date, a.assignment_type, "
                   + "s.name AS subject_name, "
                   + "COALESCE(c.status, 'NOT_STARTED') AS completion_status, "
                   + "c.submitted_at "
                   + "FROM " + TABLE_ASSIGNMENTS + " a "
                   + "JOIN " + TABLE_SUBJECTS + " s ON a.subject_id = s.id "
                   + "JOIN " + TABLE_STUDENTS + " st ON st.group_id = a.group_id "
                   + "LEFT JOIN " + TABLE_COMPLETIONS + " c ON c.assignment_id = a.id AND c.student_id = st.id "
                   + "WHERE st.id = ? "
                   + "ORDER BY a.due_date ASC";
        return db.rawQuery(sql, new String[]{studentId});
    }

    

    
    public Cursor findGradesForStudentRaw(String studentId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT g.id, g.value, g.grade_type, g.weight, g.comment, g.created_at, "
                   + "s.name AS subject_name, "
                   + "COALESCE(u.last_name || ' ' || SUBSTR(u.first_name,1,1) || '.' || COALESCE(SUBSTR(u.patronymic,1,1) || '.',''), '—') AS teacher_name "
                   + "FROM " + TABLE_GRADES + " g "
                   + "JOIN " + TABLE_SUBJECTS + " s ON g.subject_id = s.id "
                   + "LEFT JOIN " + TABLE_TEACHERS + " t ON g.teacher_id = t.id "
                   + "LEFT JOIN " + TABLE_USERS + " u ON t.user_id = u.id "
                   + "WHERE g.student_id = ? "
                   + "ORDER BY g.created_at DESC";
        return db.rawQuery(sql, new String[]{studentId});
    }

    
    public Cursor findSubjectsWithAverageForStudent(String studentId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.subject_id, s.name AS subject_name, "
                   + "ROUND(AVG(CAST(g.value AS REAL)), 2) AS avg_grade, "
                   + "COUNT(DISTINCT g.id) AS grade_count, "
                   + "u.last_name || ' ' || u.first_name || ' ' || COALESCE(u.patronymic, '') AS teacher_full_name "
                   + "FROM " + TABLE_LESSONS + " l "
                   + "JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                   + "JOIN " + TABLE_TEACHERS + " t ON l.teacher_id = t.id "
                   + "JOIN " + TABLE_USERS + " u ON t.user_id = u.id "
                   + "LEFT JOIN " + TABLE_GRADES + " g ON g.subject_id = l.subject_id AND g.student_id = ? "
                   + "WHERE l.group_id = (SELECT group_id FROM " + TABLE_STUDENTS + " WHERE id = ?) "
                   + "GROUP BY l.subject_id "
                   + "ORDER BY s.name";
        return db.rawQuery(sql, new String[]{studentId, studentId});
    }

    public String findSubjectNameById(String subjectId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE_SUBJECTS, new String[]{COLUMN_SUBJECT_NAME},
                COLUMN_SUBJECT_ID + " = ?", new String[]{subjectId}, null, null, null);
        String name = null;
        if (c.moveToFirst()) {
            name = c.getString(c.getColumnIndexOrThrow(COLUMN_SUBJECT_NAME));
        }
        c.close();
        return name;
    }

    
    public Cursor findGradesBySubjectForStudentRaw(String studentId, String subjectId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT g.id, g.value, g.grade_type, g.weight, g.comment, g.created_at, "
                   + "COALESCE(u.last_name || ' ' || u.first_name || ' ' || COALESCE(u.patronymic, ''), '—') AS teacher_name "
                   + "FROM " + TABLE_GRADES + " g "
                   + "LEFT JOIN " + TABLE_TEACHERS + " t ON g.teacher_id = t.id "
                   + "LEFT JOIN " + TABLE_USERS + " u ON t.user_id = u.id "
                   + "WHERE g.student_id = ? AND g.subject_id = ? "
                   + "ORDER BY g.created_at DESC";
        return db.rawQuery(sql, new String[]{studentId, subjectId});
    }

    
    public int findAbsenceCountBySubject(String studentId, String subjectId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT COUNT(*) FROM " + TABLE_ATTENDANCE + " a "
                   + "JOIN " + TABLE_LESSONS + " l ON a.lesson_id = l.id "
                   + "WHERE a.student_id = ? AND l.subject_id = ? AND a.status IN ('ABSENT', 'EXCUSED_ABSENT')";
        Cursor c = db.rawQuery(sql, new String[]{studentId, subjectId});
        int count = 0;
        if (c.moveToFirst()) {
            count = c.getInt(0);
        }
        c.close();
        return count;
    }

    

    
    public Cursor findLessonsForTeacherRaw(String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id, l.day_of_week, l.start_time, l.end_time, l.classroom, l.lesson_type, "
                   + "s.name AS subject_name, g.code AS group_code "
                   + "FROM " + TABLE_LESSONS + " l "
                   + "JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                   + "JOIN " + TABLE_GROUPS + " g ON l.group_id = g.id "
                   + "WHERE l.teacher_id = ? "
                   + "ORDER BY l.day_of_week, l.start_time";
        return db.rawQuery(sql, new String[]{teacherId});
    }

    
    public Cursor findTeacherLessonsForDayRaw(String teacherId, int dayOfWeek) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id, l.day_of_week, l.start_time, l.end_time, l.classroom, l.lesson_type, "
                   + "s.name AS subject_name, g.code AS group_code "
                   + "FROM " + TABLE_LESSONS + " l "
                   + "JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                   + "JOIN " + TABLE_GROUPS + " g ON l.group_id = g.id "
                   + "WHERE l.teacher_id = ? AND l.day_of_week = ? "
                   + "ORDER BY l.start_time";
        return db.rawQuery(sql, new String[]{teacherId, String.valueOf(dayOfWeek)});
    }

    
    public Cursor findTeacherScheduleForDayRaw(String teacherId, int dayOfWeek) {
        SQLiteDatabase db = getReadableDatabase();
        String dow = String.valueOf(dayOfWeek);
        String sql = "SELECT l.id, l.start_time, l.end_time, l.classroom, l.lesson_type, "
                + "'lesson' AS item_type, "
                + "s.name AS subject_name, g.code AS group_code, "
                + "l.group_id, l.subject_id, "
                + "'' AS label "
                + "FROM " + TABLE_LESSONS + " l "
                + "JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                + "JOIN " + TABLE_GROUPS + " g ON l.group_id = g.id "
                + "WHERE l.teacher_id = ? AND l.day_of_week = ? "
                + "UNION ALL "
                + "SELECT b.id, b.start_time, b.end_time, '' AS classroom, '' AS lesson_type, "
                + "'break' AS item_type, "
                + "'' AS subject_name, '' AS group_code, "
                + "'' AS group_id, '' AS subject_id, "
                + "b.label "
                + "FROM " + TABLE_BREAKS + " b "
                + "WHERE (b.group_id IN (SELECT DISTINCT l2.group_id FROM "
                + TABLE_LESSONS + " l2 WHERE l2.teacher_id = ? AND l2.day_of_week = ?) "
                + "OR b.group_id IS NULL) "
                + "AND (b.day_of_week = ? OR b.day_of_week IS NULL) "
                + "ORDER BY start_time";
        return db.rawQuery(sql, new String[]{teacherId, dow, teacherId, dow, dow});
    }

    
    public Cursor findAssignmentsForTeacherWithStatsRaw(String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.title, a.due_date, g.code AS group_code, "
                   + "COUNT(c.id) AS total, "
                   + "SUM(CASE WHEN c.status IN ('SUBMITTED','COMPLETED') THEN 1 ELSE 0 END) AS submitted "
                   + "FROM " + TABLE_ASSIGNMENTS + " a "
                   + "JOIN " + TABLE_GROUPS + " g ON a.group_id = g.id "
                   + "LEFT JOIN " + TABLE_COMPLETIONS + " c ON c.assignment_id = a.id "
                   + "WHERE a.teacher_id = ? "
                   + "GROUP BY a.id ORDER BY a.due_date ASC";
        return db.rawQuery(sql, new String[]{teacherId});
    }

    
    public Cursor findAssignmentsForTeacherByDateRaw(String teacherId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.title, a.due_date, g.code AS group_code, g.id AS group_id, "
                   + "COUNT(c.id) AS total, "
                   + "SUM(CASE WHEN c.status IN ('SUBMITTED','COMPLETED') THEN 1 ELSE 0 END) AS submitted "
                   + "FROM " + TABLE_ASSIGNMENTS + " a "
                   + "JOIN " + TABLE_GROUPS + " g ON a.group_id = g.id "
                   + "LEFT JOIN " + TABLE_COMPLETIONS + " c ON c.assignment_id = a.id "
                   + "WHERE a.teacher_id = ? AND a." + COLUMN_ASSIGNED_DATE + " = ? "
                   + "GROUP BY a.id ORDER BY a.due_date ASC";
        return db.rawQuery(sql, new String[]{teacherId, date});
    }

    

    
    public Cursor findGroupsForTeacherRaw(String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT DISTINCT g.id, g.code, g.name, g.max_students, "
                   + "(SELECT COUNT(*) FROM " + TABLE_STUDENTS + " st WHERE st.group_id = g.id) AS students_count "
                   + "FROM " + TABLE_GROUPS + " g "
                   + "JOIN " + TABLE_LESSONS + " l ON l.group_id = g.id "
                   + "WHERE l.teacher_id = ? ORDER BY g.code";
        return db.rawQuery(sql, new String[]{teacherId});
    }

    
    public Cursor findSubjectsForTeacherRaw(String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT DISTINCT s.id, s.name, s.description "
                   + "FROM " + TABLE_SUBJECTS + " s "
                   + "JOIN " + TABLE_LESSONS + " l ON l.subject_id = s.id "
                   + "WHERE l.teacher_id = ? ORDER BY s.name";
        return db.rawQuery(sql, new String[]{teacherId});
    }

    

    
    public Cursor findStudentsInGroupRaw(String groupId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT st.id AS student_id, "
                   + "u.last_name || ' ' || SUBSTR(u.first_name,1,1) || '.' AS student_name "
                   + "FROM " + TABLE_STUDENTS + " st "
                   + "JOIN " + TABLE_USERS + " u ON st.user_id = u.id "
                   + "WHERE st.group_id = ? ORDER BY u.last_name";
        return db.rawQuery(sql, new String[]{groupId});
    }

    public List<String> findStudentUserIdsInGroup(String groupId) {
        List<String> ids = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery(
                "SELECT st.id FROM " + TABLE_STUDENTS + " st WHERE st.group_id = ?",
                new String[]{groupId});
        while (c.moveToNext()) {
            ids.add(c.getString(0));
        }
        c.close();
        return ids;
    }

    
    public Cursor findGradesForGroupSubjectRaw(String groupId, String subjectId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT g.id AS grade_id, g.student_id, g.value, g.grade_type, g.created_at, g.lesson_id "
                   + "FROM " + TABLE_GRADES + " g "
                   + "JOIN " + TABLE_STUDENTS + " st ON g.student_id = st.id "
                   + "WHERE st.group_id = ? AND g.subject_id = ? "
                   + "ORDER BY g.student_id, g.created_at";
        return db.rawQuery(sql, new String[]{groupId, subjectId});
    }

    public Cursor findGradesForGroupSubjectInPeriod(String groupId, String subjectId, String startDate, String endDate) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT g.id AS grade_id, g.student_id, g.value, g.grade_type, g.created_at "
                   + "FROM " + TABLE_GRADES + " g "
                   + "JOIN " + TABLE_STUDENTS + " st ON g.student_id = st.id "
                   + "WHERE st.group_id = ? AND g.subject_id = ? "
                   + "AND g.created_at >= ? AND g.created_at < ? "
                   + "ORDER BY g.student_id, g.created_at";
        return db.rawQuery(sql, new String[]{groupId, subjectId, startDate, endDate});
    }

    

    
    public Cursor findLessonByIdRaw(String lessonId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id, l.day_of_week, l.start_time, l.end_time, l.classroom, l.lesson_type, l.group_id, l.subject_id, "
                + "s.name AS subject_name, g.code AS group_code, g.name AS group_name, l.lesson_topic "
                + "FROM " + TABLE_LESSONS + " l "
                + "JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                + "JOIN " + TABLE_GROUPS + " g ON l.group_id = g.id "
                + "WHERE l.id = ?";
        return db.rawQuery(sql, new String[]{lessonId});
    }

    
    public boolean updateLessonTopic(String lessonId, String topic) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_LESSON_TOPIC, topic);
        int rows = db.update(TABLE_LESSONS, values, COLUMN_LESSON_ID + " = ?", new String[]{lessonId});
        if (rows > 0 && context != null) {
            pushLessonUpdateIfPossible(lessonId);
        }
        return rows > 0;
    }

    private void pushLessonUpdateIfPossible(String lessonId) {
        if (context == null) return;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_LESSONS, new String[]{
                            COLUMN_LESSON_GROUP_ID, COLUMN_LESSON_SUBJECT_ID, COLUMN_LESSON_TEACHER_ID,
                            COLUMN_DAY_OF_WEEK, COLUMN_START_TIME, COLUMN_END_TIME, COLUMN_CLASSROOM,
                            COLUMN_LESSON_TYPE, COLUMN_WEEK_NUMBER, COLUMN_IS_ALTERNATING, COLUMN_LESSON_TOPIC},
                    COLUMN_LESSON_ID + " = ?", new String[]{lessonId}, null, null, null);
            if (!c.moveToFirst()) return;
            Map<String, Object> body = new HashMap<>();
            body.put("groupId", safeApiInt(c.getString(0)));
            body.put("subjectId", safeApiInt(c.getString(1)));
            body.put("teacherId", resolveTeacherIdForApi(c.getString(2)));
            body.put("dayOfWeek", c.getInt(3));
            body.put("startTime", c.getString(4));
            body.put("endTime", c.getString(5));
            body.put("classroom", c.getString(6));
            body.put("lessonType", c.getString(7));
            body.put("weekNumber", c.isNull(8) ? 1 : c.getInt(8));
            body.put("isAlternatingWeek", c.getInt(9) == 1);
            body.put("lessonTopic", c.getString(10));
            ServerSyncManager.lessonUpdate(context, lessonId, body);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    
    public Cursor findAttendanceByLessonAndDateRaw(String lessonId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.student_id, a.status, a.comment "
                + "FROM " + TABLE_ATTENDANCE + " a "
                + "WHERE a.lesson_id = ? AND a.date = ?";
        return db.rawQuery(sql, new String[]{lessonId, date});
    }

    
    public Cursor findGradesByLessonRaw(String lessonId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT g.id, g.student_id, g.value, g.comment "
                + "FROM " + TABLE_GRADES + " g "
                + "WHERE g.lesson_id = ?";
        return db.rawQuery(sql, new String[]{lessonId});
    }

    
    public Cursor findGradesByLessonWithDetailsRaw(String lessonId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT g.id, g.student_id, g.value, g.grade_type, g.created_at, g.comment "
                + "FROM " + TABLE_GRADES + " g "
                + "WHERE g.lesson_id = ? "
                + "ORDER BY g.student_id, g.created_at";
        return db.rawQuery(sql, new String[]{lessonId});
    }

    
    public Cursor findGradesForGroupSubjectOnDateRaw(String groupId, String subjectId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT g.id, g.student_id, g.value, g.grade_type, g.created_at, g.comment "
                + "FROM " + TABLE_GRADES + " g "
                + "JOIN " + TABLE_STUDENTS + " st ON g.student_id = st.id "
                + "WHERE st.group_id = ? AND g.subject_id = ? "
                + "AND substr(g.created_at, 1, 10) = ? "
                + "ORDER BY g.student_id, g.created_at";
        return db.rawQuery(sql, new String[]{groupId, subjectId, date});
    }

    
    public int countGradesForLessonOnDate(String lessonId, String date) {
        if (lessonId == null || date == null) return 0;
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT COUNT(*) FROM " + TABLE_GRADES + " g "
                + "WHERE g.lesson_id = ? AND substr(g.created_at, 1, 10) = ?";
        try (Cursor c = db.rawQuery(sql, new String[]{lessonId, date})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public int countGradesForGroupSubjectOnDate(String groupId, String subjectId, String date) {
        if (groupId == null || subjectId == null || date == null) return 0;
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT COUNT(*) FROM " + TABLE_GRADES + " g "
                + "JOIN " + TABLE_STUDENTS + " st ON g.student_id = st.id "
                + "WHERE st.group_id = ? AND g.subject_id = ? AND substr(g.created_at, 1, 10) = ?";
        try (Cursor c = db.rawQuery(sql, new String[]{groupId, subjectId, date})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    
    public int countGradesForLessonDay(String lessonId, String groupId, String subjectId, String date) {
        if (groupId == null || subjectId == null || date == null) {
            return countGradesForLessonOnDate(lessonId, date);
        }
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT COUNT(DISTINCT g.id) FROM " + TABLE_GRADES + " g "
                + "JOIN " + TABLE_STUDENTS + " st ON g.student_id = st.id "
                + "WHERE st.group_id = ? AND g.subject_id = ? "
                + "AND substr(g.created_at, 1, 10) = ? "
                + "AND (g.lesson_id = ? OR g.lesson_id IS NULL OR TRIM(g.lesson_id) = '')";
        try (Cursor c = db.rawQuery(sql, new String[]{groupId, subjectId, date, lessonId})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    
    public String findFirstLessonIdForGroupSubjectDay(String groupId, String subjectId, int dayOfWeek) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE_LESSONS,
                new String[]{COLUMN_LESSON_ID},
                COLUMN_LESSON_GROUP_ID + " = ? AND " + COLUMN_LESSON_SUBJECT_ID + " = ? AND "
                        + COLUMN_DAY_OF_WEEK + " = ?",
                new String[]{groupId, subjectId, String.valueOf(dayOfWeek)},
                null, null,
                COLUMN_START_TIME + " ASC",
                "1")) {
            if (c.moveToFirst()) return c.getString(0);
        }
        return "";
    }

    
    public Cursor findLatestHomeworkForSubjectGroup(String subjectId, String groupId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.title, a.description, a.due_date, a.assigned_date, a.max_points "
                + "FROM " + TABLE_ASSIGNMENTS + " a "
                + "WHERE a.subject_id = ? AND a.group_id = ? AND a.assignment_type = 'HOMEWORK' "
                + "ORDER BY a.assigned_date DESC LIMIT 1";
        return db.rawQuery(sql, new String[]{subjectId, groupId});
    }

    public Cursor findHomeworkForSubjectGroupByDate(String subjectId, String groupId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.title, a.description, a.due_date, a.assigned_date, a.max_points "
                + "FROM " + TABLE_ASSIGNMENTS + " a "
                + "WHERE a.subject_id = ? AND a.group_id = ? AND a.assignment_type = 'HOMEWORK' "
                + "AND a.assigned_date = ? "
                + "ORDER BY a.assigned_date DESC LIMIT 1";
        return db.rawQuery(sql, new String[]{subjectId, groupId, date});
    }

    
    public long upsertAttendance(String lessonId, String date, String studentId,
                                          String status, String comment, String teacherId) {
        SQLiteDatabase db = getWritableDatabase();
        String resolvedTeacherId = resolveTeacherIdForStorage(teacherId);
        
        ContentValues values = new ContentValues();
        values.put(COLUMN_ATTENDANCE_STATUS, status);
        values.put(COLUMN_ATTENDANCE_COMMENT, comment);
        values.put(COLUMN_ATTENDANCE_MARKED_BY, resolvedTeacherId);
        int rows = db.update(TABLE_ATTENDANCE, values,
                COLUMN_ATTENDANCE_STUDENT_ID + " = ? AND " + COLUMN_ATTENDANCE_LESSON_ID + " = ? AND " + COLUMN_ATTENDANCE_DATE + " = ?",
                new String[]{studentId, lessonId, date});
        if (rows > 0) {
            String existingId = findAttendanceId(studentId, lessonId, date);
            if (existingId != null && context != null) {
                Map<String, Object> body = new HashMap<>();
                body.put("studentId", safeApiInt(studentId));
                body.put("lessonId", safeApiInt(lessonId));
                body.put("date", date);
                body.put("status", status);
                body.put("comment", comment);
                body.put("markedBy", resolveTeacherIdForApi(teacherId));
                if (isServerNumericId(existingId)) {
                    ServerSyncManager.attendanceUpdate(context, existingId, body);
                } else {
                    ServerSyncManager.attendanceCreate(context, existingId, body);
                }
            }
            return rows;
        }
        
        String localId = UUID.randomUUID().toString();
        ContentValues insertValues = new ContentValues();
        insertValues.put(COLUMN_ATTENDANCE_ID, localId);
        insertValues.put(COLUMN_ATTENDANCE_STUDENT_ID, studentId);
        insertValues.put(COLUMN_ATTENDANCE_LESSON_ID, lessonId);
        insertValues.put(COLUMN_ATTENDANCE_DATE, date);
        insertValues.put(COLUMN_ATTENDANCE_STATUS, status);
        insertValues.put(COLUMN_ATTENDANCE_COMMENT, comment);
        insertValues.put(COLUMN_ATTENDANCE_MARKED_BY, resolvedTeacherId);
        long res = db.insert(TABLE_ATTENDANCE, null, insertValues);
        if (res != -1 && context != null) {
            Map<String, Object> body = new HashMap<>();
            body.put("studentId", safeApiInt(studentId));
            body.put("lessonId", safeApiInt(lessonId));
            body.put("date", date);
            body.put("status", status);
            body.put("comment", comment);
            body.put("markedBy", resolveTeacherIdForApi(teacherId));
            ServerSyncManager.attendanceCreate(context, localId, body);
        }
        return res;
    }

    private String findAttendanceId(String studentId, String lessonId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_ATTENDANCE, new String[]{COLUMN_ATTENDANCE_ID},
                    COLUMN_ATTENDANCE_STUDENT_ID + " = ? AND " + COLUMN_ATTENDANCE_LESSON_ID + " = ? AND " + COLUMN_ATTENDANCE_DATE + " = ?",
                    new String[]{studentId, lessonId, date}, null, null, null);
            if (c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    public Cursor findAttendanceForGroupInPeriod(String groupId, String startDate, String endDate) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.student_id, a.lesson_id, a.date, a.status "
                + "FROM " + TABLE_ATTENDANCE + " a "
                + "JOIN " + TABLE_STUDENTS + " st ON a.student_id = st.id "
                + "WHERE st.group_id = ? AND a.date >= ? AND a.date < ?";
        return db.rawQuery(sql, new String[]{groupId, startDate, endDate});
    }

    public int deleteAttendanceByLessonAndDate(String studentId, String lessonId, String date) {
        SQLiteDatabase db = getWritableDatabase();
        String existingId = findAttendanceId(studentId, lessonId, date);
        if (existingId != null) {
            ServerSyncManager.attendanceDelete(context, existingId);
        }
        return db.delete(TABLE_ATTENDANCE,
                COLUMN_ATTENDANCE_STUDENT_ID + " = ? AND " + COLUMN_ATTENDANCE_LESSON_ID + " = ? AND " + COLUMN_ATTENDANCE_DATE + " = ?",
                new String[]{studentId, lessonId, date});
    }

    
    public long insertGradeForLesson(String studentId, String subjectId, String teacherId,
                                              int value, String gradeType, String lessonId, String comment) {
        String localId = UUID.randomUUID().toString();
        String resolvedTeacherId = resolveTeacherIdForStorage(teacherId);
        ContentValues values = new ContentValues();
        values.put(COLUMN_GRADE_ID, localId);
        values.put(COLUMN_GRADE_STUDENT_ID, studentId);
        values.put(COLUMN_GRADE_SUBJECT_ID, subjectId);
        values.put(COLUMN_GRADE_TEACHER_ID, resolvedTeacherId);
        values.put(COLUMN_GRADE_VALUE, value);
        values.put(COLUMN_GRADE_TYPE, normalizeGradeTypeForStorage(gradeType));
        values.put(COLUMN_GRADE_LESSON_ID, lessonId);
        values.put(COLUMN_GRADE_COMMENT, comment);
        values.put(COLUMN_GRADE_WEIGHT, 1);
        SQLiteDatabase db = getWritableDatabase();
        long result = db.insert(TABLE_GRADES, null, values);
        if (result != -1) {
            if (context != null) {
                Map<String, Object> body = new HashMap<>();
                body.put("studentId", safeApiInt(studentId));
                body.put("subjectId", safeApiInt(subjectId));
                body.put("teacherId", resolveTeacherIdForApi(teacherId));
                body.put("value", value);
                body.put("gradeType", normalizeGradeTypeForStorage(gradeType));
                body.put("comment", comment != null ? comment : "");
                body.put("lessonId", safeApiInt(lessonId));
                body.put("weight", 1);
                ServerSyncManager.gradeCreate(context, localId, body);
            }
            String subjectName = findSubjectNameById(subjectId);
            if (subjectName == null) subjectName = "Предмет";
            insertNotification(studentId, "Новая оценка",
                    subjectName + ": " + formatGradeText(value, gradeType), "NEW_GRADE");
        }
        return result;
    }

    
    public long insertGradeForLesson(String studentId, String subjectId, String teacherId,
                                     int value, String gradeType, String comment, String lessonId, String fullDate) {
        String localId = UUID.randomUUID().toString();
        String resolvedTeacherId = resolveTeacherIdForStorage(teacherId);
        ContentValues values = new ContentValues();
        values.put(COLUMN_GRADE_ID, localId);
        values.put(COLUMN_GRADE_STUDENT_ID, studentId);
        values.put(COLUMN_GRADE_SUBJECT_ID, subjectId);
        values.put(COLUMN_GRADE_TEACHER_ID, resolvedTeacherId);
        values.put(COLUMN_GRADE_VALUE, value);
        values.put(COLUMN_GRADE_TYPE, normalizeGradeTypeForStorage(gradeType));
        values.put(COLUMN_GRADE_LESSON_ID, lessonId);
        values.put(COLUMN_GRADE_COMMENT, comment);
        values.put(COLUMN_GRADE_WEIGHT, 1);
        values.put(COLUMN_GRADE_CREATED, fullDate + " 00:00:00");
        SQLiteDatabase db = getWritableDatabase();
        long result = db.insert(TABLE_GRADES, null, values);
        if (result != -1) {
            if (context != null) {
                Map<String, Object> body = new HashMap<>();
                body.put("studentId", safeApiInt(studentId));
                body.put("subjectId", safeApiInt(subjectId));
                body.put("teacherId", resolveTeacherIdForApi(teacherId));
                body.put("value", value);
                body.put("gradeType", normalizeGradeTypeForStorage(gradeType));
                body.put("comment", comment != null ? comment : "");
                body.put("lessonId", safeApiInt(lessonId));
                body.put("weight", 1);
                body.put("createdAt", toIsoDateTime(fullDate + " 00:00:00"));
                ServerSyncManager.gradeCreate(context, localId, body);
            }
            String subjectName = findSubjectNameById(subjectId);
            if (subjectName == null) subjectName = "Предмет";
            insertNotification(studentId, "Новая оценка",
                    subjectName + ": " + formatGradeText(value, gradeType), "NEW_GRADE");
        }
        return result;
    }

    
    public int deleteGradeForLesson(String lessonId, String studentId) {
        SQLiteDatabase db = getWritableDatabase();
        
        
        if (context != null) {
            Cursor c = null;
            try {
                c = db.query(TABLE_GRADES, new String[]{COLUMN_GRADE_ID},
                        COLUMN_GRADE_LESSON_ID + " = ? AND " + COLUMN_GRADE_STUDENT_ID + " = ?",
                        new String[]{lessonId, studentId}, null, null, null);
                while (c.moveToNext()) {
                    ServerSyncManager.gradeDelete(context, c.getString(0));
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.close();
            }
        }
        return db.delete(TABLE_GRADES,
                COLUMN_GRADE_LESSON_ID + " = ? AND " + COLUMN_GRADE_STUDENT_ID + " = ?",
                new String[]{lessonId, studentId});
    }

    

    
    public Cursor findAssignmentByIdRaw(String assignmentId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.title, a.description, a.due_date, "
                   + "s." + COLUMN_SUBJECT_NAME + " AS subject_name, "
                   + "g." + COLUMN_GROUP_CODE + " AS group_code, "
                   + "a." + COLUMN_ASSIGNMENT_SUBJECT_ID + ", "
                   + "a." + COLUMN_ASSIGNMENT_GROUP_ID + " "
                   + "FROM " + TABLE_ASSIGNMENTS + " a "
                   + "JOIN " + TABLE_SUBJECTS + " s ON a." + COLUMN_ASSIGNMENT_SUBJECT_ID + " = s." + COLUMN_SUBJECT_ID + " "
                   + "JOIN " + TABLE_GROUPS + " g ON a." + COLUMN_ASSIGNMENT_GROUP_ID + " = g." + COLUMN_GROUP_ID + " "
                   + "WHERE a." + COLUMN_ASSIGNMENT_ID + " = ?";
        return db.rawQuery(sql, new String[]{assignmentId});
    }

    

    
    public String insertAssignment(String title,
                                   String description,
                                   String subjectId,
                                   String teacherId,
                                   String groupId,
                                   String assignedDate,
                                   String dueDate,
                                   String assignmentType,
                                   Integer maxPoints) {
        String localId = UUID.randomUUID().toString();
        ContentValues values = new ContentValues();
        values.put(COLUMN_ASSIGNMENT_ID, localId);
        values.put(COLUMN_ASSIGNMENT_TITLE, title);
        values.put(COLUMN_ASSIGNMENT_DESC, description);
        values.put(COLUMN_ASSIGNMENT_SUBJECT_ID, subjectId);
        values.put(COLUMN_ASSIGNMENT_TEACHER_ID, teacherId);
        values.put(COLUMN_ASSIGNMENT_GROUP_ID, groupId);
        values.put(COLUMN_ASSIGNED_DATE, assignedDate);
        values.put(COLUMN_DUE_DATE, dueDate);
        values.put(COLUMN_ASSIGNMENT_TYPE, assignmentType != null ? assignmentType : "HOMEWORK");
        values.put(COLUMN_MAX_POINTS, maxPoints != null ? maxPoints : 10);

        SQLiteDatabase db = getWritableDatabase();
        long res = db.insert(TABLE_ASSIGNMENTS, null, values);
        if (res == -1) return null;

        if (context != null) {
            Map<String, Object> body = new HashMap<>();
            body.put("title", title);
            body.put("description", description);
            body.put("subjectId", subjectId);
            body.put("teacherId", teacherId);
            body.put("groupId", groupId);
            body.put("assignedDate", assignedDate);
            body.put("dueDate", dueDate);
            body.put("assignmentType", assignmentType != null ? assignmentType : "HOMEWORK");
            body.put("maxPoints", maxPoints != null ? maxPoints : 10);
            ServerSyncManager.assignmentCreate(context, localId, body);
        }
        return localId;
    }

    
    public boolean updateAssignmentDescription(String assignmentId, String description) {
        SQLiteDatabase db = getWritableDatabase();
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(COLUMN_ASSIGNMENT_DESC, description);
        int rows = db.update(TABLE_ASSIGNMENTS, values,
                COLUMN_ASSIGNMENT_ID + " = ?", new String[]{assignmentId});
        if (rows > 0 && context != null) {
            pushAssignmentUpdateIfPossible(assignmentId);
        }
        return rows > 0;
    }

    
    public boolean updateAssignmentTitleAndDue(String assignmentId, String title, String dueDate) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        if (title != null) values.put(COLUMN_ASSIGNMENT_TITLE, title);
        if (dueDate != null) values.put(COLUMN_DUE_DATE, dueDate);
        if (values.size() == 0) return false;
        int rows = db.update(TABLE_ASSIGNMENTS, values,
                COLUMN_ASSIGNMENT_ID + " = ?", new String[]{assignmentId});
        if (rows > 0 && context != null) {
            pushAssignmentUpdateIfPossible(assignmentId);
        }
        return rows > 0;
    }

    
    public boolean deleteAssignmentById(String assignmentId) {
        if (context != null) {
            ServerSyncManager.assignmentDelete(context, assignmentId);
        }
        SQLiteDatabase db = getWritableDatabase();
        
        int rows = db.delete(TABLE_ASSIGNMENTS, COLUMN_ASSIGNMENT_ID + " = ?",
                new String[]{assignmentId});
        return rows > 0;
    }

    
    private void pushAssignmentUpdateIfPossible(String assignmentId) {
        if (context == null) return;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_ASSIGNMENTS, new String[]{
                            COLUMN_ASSIGNMENT_TITLE, COLUMN_ASSIGNMENT_DESC, COLUMN_ASSIGNMENT_SUBJECT_ID,
                            COLUMN_ASSIGNMENT_TEACHER_ID, COLUMN_ASSIGNMENT_GROUP_ID, COLUMN_ASSIGNED_DATE,
                            COLUMN_DUE_DATE, COLUMN_ASSIGNMENT_TYPE, COLUMN_MAX_POINTS},
                    COLUMN_ASSIGNMENT_ID + " = ?", new String[]{assignmentId},
                    null, null, null);
            if (!c.moveToFirst()) return;
            Map<String, Object> body = new HashMap<>();
            body.put("title", c.getString(0));
            body.put("description", c.getString(1));
            body.put("subjectId", safeApiInt(c.getString(2)));
            body.put("teacherId", resolveTeacherIdForApi(c.getString(3)));
            body.put("groupId", safeApiInt(c.getString(4)));
            body.put("assignedDate", c.getString(5));
            body.put("dueDate", c.getString(6));
            body.put("assignmentType", c.getString(7) != null ? c.getString(7) : "HOMEWORK");
            body.put("maxPoints", c.isNull(8) ? 10 : c.getInt(8));
            ServerSyncManager.assignmentUpdate(context, assignmentId, body);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    

    
    public Cursor findSubmissionsForAssignmentRaw(String assignmentId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT u.last_name || ' ' || u.first_name AS student_name, "
                   + "c.status, c.submitted_at "
                   + "FROM " + TABLE_COMPLETIONS + " c "
                   + "JOIN " + TABLE_STUDENTS + " st ON c.student_id = st.id "
                   + "JOIN " + TABLE_USERS + " u ON st.user_id = u.id "
                   + "WHERE c.assignment_id = ? ORDER BY u.last_name";
        return db.rawQuery(sql, new String[]{assignmentId});
    }

    
    public Cursor findFirstAssignmentForTeacherRaw(String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.title, a.description, a.due_date "
                   + "FROM " + TABLE_ASSIGNMENTS + " a "
                   + "WHERE a.teacher_id = ? ORDER BY a.due_date ASC LIMIT 1";
        return db.rawQuery(sql, new String[]{teacherId});
    }

    
    public Cursor findAssignmentsForTeacherAndGroupRaw(String teacherId, String groupId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id, a.title, a.description, a.due_date, g.code AS group_code, "
                   + "s.name AS subject_name, "
                   + "COUNT(c.id) AS total, "
                   + "SUM(CASE WHEN c.status IN ('SUBMITTED','COMPLETED') THEN 1 ELSE 0 END) AS submitted, "
                   + "SUM(CASE WHEN c.status = 'NOT_STARTED' AND a.due_date < date('now') THEN 1 ELSE 0 END) AS overdue_count, "
                   + "SUM(CASE WHEN c.status = 'SUBMITTED' THEN 1 ELSE 0 END) AS on_review "
                   + "FROM " + TABLE_ASSIGNMENTS + " a "
                   + "JOIN " + TABLE_GROUPS + " g ON a.group_id = g.id "
                   + "JOIN " + TABLE_SUBJECTS + " s ON a.subject_id = s.id "
                   + "LEFT JOIN " + TABLE_COMPLETIONS + " c ON c.assignment_id = a.id "
                   + "WHERE a.teacher_id = ? AND a.group_id = ? "
                   + "GROUP BY a.id ORDER BY a.due_date DESC";
        return db.rawQuery(sql, new String[]{teacherId, groupId});
    }

    
    public Cursor findSubmissionsForAssignmentWithDetailsRaw(String assignmentId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT c.id AS completion_id, st.id AS student_id, "
                   + "COALESCE(c.status, 'NOT_STARTED') AS status, "
                   + "c.submitted_at, c.received_points, c.student_comment, c.graded_at, "
                   + "u.last_name || ' ' || u.first_name AS student_name "
                   + "FROM " + TABLE_ASSIGNMENTS + " a "
                   + "JOIN " + TABLE_STUDENTS + " st ON st.group_id = a.group_id "
                   + "JOIN " + TABLE_USERS + " u ON st.user_id = u.id "
                   + "LEFT JOIN " + TABLE_COMPLETIONS + " c ON c.assignment_id = a.id AND c.student_id = st.id "
                   + "WHERE a.id = ? "
                   + "ORDER BY u.last_name";
        return db.rawQuery(sql, new String[]{assignmentId});
    }

    
    public boolean gradeHomeworkCompletion(String completionId, String status, Integer receivedPoints, String comment) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_COMPLETION_STATUS, status);
        if (receivedPoints != null) {
            values.put(COLUMN_RECEIVED_POINTS, receivedPoints);
        }
        if (comment != null) {
            values.put(COLUMN_STUDENT_COMMENT, comment);
        }
        if ("COMPLETED".equals(status)) {
            values.put(COLUMN_GRADED_AT, nowISO());
        }
        int rows = db.update(TABLE_COMPLETIONS, values,
                COLUMN_COMPLETION_ID + " = ?", new String[]{completionId});
        if (rows > 0 && context != null) {
            Map<String, Object> body = new HashMap<>();
            body.put("status", status);
            body.put("receivedPoints", receivedPoints);
            body.put("studentComment", comment);
            body.put("gradedAt", "COMPLETED".equals(status) ? nowISO() : null);
            ServerSyncManager.homeworkCompletionUpdate(context, completionId, body);
        }
        return rows > 0;
    }

    
    public String findLessonIdByAssignment(String assignmentId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a." + COLUMN_ASSIGNMENT_SUBJECT_ID + ", a." + COLUMN_ASSIGNMENT_TEACHER_ID
                + ", a." + COLUMN_ASSIGNMENT_GROUP_ID + ", a." + COLUMN_DUE_DATE
                + " FROM " + TABLE_ASSIGNMENTS + " a WHERE a." + COLUMN_ASSIGNMENT_ID + " = ?";
        Cursor c = db.rawQuery(sql, new String[]{assignmentId});
        String lessonId = null;
        if (c.moveToFirst()) {
            String subjectId = c.getString(0);
            String teacherId = c.getString(1);
            String groupId = c.getString(2);
            String dueDate = c.getString(3);
            
            String lessonSql = "SELECT l." + COLUMN_LESSON_ID
                    + " FROM " + TABLE_LESSONS + " l"
                    + " WHERE l." + COLUMN_LESSON_GROUP_ID + " = ?"
                    + " AND l." + COLUMN_LESSON_SUBJECT_ID + " = ?"
                    + " AND l." + COLUMN_LESSON_TEACHER_ID + " = ?"
                    + " LIMIT 1";
            Cursor lc = db.rawQuery(lessonSql, new String[]{groupId, subjectId, teacherId});
            if (lc.moveToFirst()) {
                lessonId = lc.getString(0);
            }
            lc.close();
        }
        c.close();
        return lessonId;
    }

    
    public boolean gradeHomeworkWithGrade(String completionId, String studentId, String assignmentId,
                                           int gradeValue, String comment) {
        
        boolean ok = gradeHomeworkCompletion(completionId, "COMPLETED", gradeValue, comment);
        if (!ok) return false;

        
        String lessonId = findLessonIdByAssignment(assignmentId);
        if (lessonId == null) return ok;

        
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT " + COLUMN_ASSIGNMENT_SUBJECT_ID + ", " + COLUMN_ASSIGNMENT_TEACHER_ID
                + " FROM " + TABLE_ASSIGNMENTS + " WHERE " + COLUMN_ASSIGNMENT_ID + " = ?";
        Cursor c = db.rawQuery(sql, new String[]{assignmentId});
        if (c.moveToFirst()) {
            String subjectId = c.getString(0);
            String teacherId = c.getString(1);
            
            deleteGradeForLesson(lessonId, studentId);
            insertGradeForLesson(studentId, subjectId, teacherId, gradeValue, "HOMEWORK", lessonId, comment);
        }
        c.close();
        return true;
    }

    
    public void createCompletionsForAssignment(String assignmentId, String groupId) {
        createHomeworkCompletions(assignmentId, groupId);
    }

    

    
    public Cursor findStudentsByGroupForTeacher(String groupId, String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT st.id AS student_id, "
                + "u.last_name || ' ' || u.first_name || ' ' || COALESCE(u.patronymic, '') AS student_name, "
                + "u.phone_number, g.code AS group_code "
                + "FROM " + TABLE_STUDENTS + " st "
                + "JOIN " + TABLE_USERS + " u ON st.user_id = u.id "
                + "JOIN " + TABLE_GROUPS + " g ON st.group_id = g.id "
                + "WHERE st.group_id = ? ORDER BY u.last_name";
        return db.rawQuery(sql, new String[]{groupId});
    }

    
    public Cursor findGradesByStudentForTeacher(String studentId, String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT g.id AS grade_id, g.value, g.grade_type, g.created_at, g.comment, "
                + "s.name AS subject_name "
                + "FROM " + TABLE_GRADES + " g "
                + "JOIN " + TABLE_SUBJECTS + " s ON g.subject_id = s.id "
                + "WHERE g.student_id = ? AND g.teacher_id = ? "
                + "ORDER BY g.created_at DESC";
        return db.rawQuery(sql, new String[]{studentId, teacherId});
    }

    
    public Cursor findAttendanceByStudentForTeacher(String studentId, String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT a.id AS att_id, a.date, a.status, a.comment, "
                + "l.lesson_topic, l.start_time, l.end_time, s.name AS subject_name "
                + "FROM " + TABLE_ATTENDANCE + " a "
                + "JOIN " + TABLE_LESSONS + " l ON a.lesson_id = l.id "
                + "JOIN " + TABLE_SUBJECTS + " s ON l.subject_id = s.id "
                + "WHERE a.student_id = ? AND l.teacher_id = ? "
                + "ORDER BY a.date DESC";
        return db.rawQuery(sql, new String[]{studentId, teacherId});
    }

    
    public Cursor findLessonByGroupSubjectTeacher(String groupId, String subjectId, String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id, l.lesson_topic, l.start_time, l.end_time, l.classroom, l.lesson_type "
                + "FROM " + TABLE_LESSONS + " l "
                + "WHERE l.group_id = ? AND l.subject_id = ? AND l.teacher_id = ? "
                + "LIMIT 1";
        return db.rawQuery(sql, new String[]{groupId, subjectId, teacherId});
    }

    
    public Cursor findLessonsByGroupSubjectTeacher(String groupId, String subjectId, String teacherId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id, l.day_of_week "
                + "FROM " + TABLE_LESSONS + " l "
                + "WHERE l.group_id = ? AND l.subject_id = ? AND l.teacher_id = ? "
                + "ORDER BY l.day_of_week";
        return db.rawQuery(sql, new String[]{groupId, subjectId, teacherId});
    }

    
    public Cursor findLessonsForGroupSubject(String groupId, String subjectId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id, l.day_of_week, l.start_time, l.end_time, l.classroom, "
                + "l.lesson_type, l.lesson_topic, l.week_number, g.code AS group_code "
                + "FROM " + TABLE_LESSONS + " l "
                + "JOIN " + TABLE_GROUPS + " g ON l.group_id = g.id "
                + "WHERE l.group_id = ? AND l.subject_id = ? "
                + "ORDER BY l.day_of_week, l.start_time";
        return db.rawQuery(sql, new String[]{groupId, subjectId});
    }

    
    public Cursor findAllLessonsForSubjectRaw(String subjectId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT l.id, l.group_id, l.day_of_week, l.start_time, l.end_time, l.classroom, "
                + "l.lesson_type, l.lesson_topic, l.week_number, g.code AS group_code "
                + "FROM " + TABLE_LESSONS + " l "
                + "JOIN " + TABLE_GROUPS + " g ON l.group_id = g.id "
                + "WHERE l.subject_id = ? "
                + "ORDER BY g.code, l.day_of_week, l.start_time";
        return db.rawQuery(sql, new String[]{subjectId});
    }

    

    
    public Cursor findGradeByStudentSubjectDate(String studentId, String subjectId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT id, value, lesson_id FROM " + TABLE_GRADES
                + " WHERE " + COLUMN_GRADE_STUDENT_ID + " = ? AND " + COLUMN_GRADE_SUBJECT_ID + " = ? "
                + " AND DATE(" + COLUMN_GRADE_CREATED + ") = DATE(?) LIMIT 1";
        return db.rawQuery(sql, new String[]{studentId, subjectId, date});
    }

    
    public long insertGradeSimple(String studentId, String subjectId, String teacherId,
                                   int value, String gradeType, String comment) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_GRADE_ID, UUID.randomUUID().toString());
        values.put(COLUMN_GRADE_STUDENT_ID, studentId);
        values.put(COLUMN_GRADE_SUBJECT_ID, subjectId);
        values.put(COLUMN_GRADE_TEACHER_ID, teacherId);
        values.put(COLUMN_GRADE_VALUE, value);
        values.put(COLUMN_GRADE_TYPE, gradeType);
        values.put(COLUMN_GRADE_COMMENT, comment);
        values.put(COLUMN_GRADE_WEIGHT, 1);
        SQLiteDatabase db = getWritableDatabase();
        long result = db.insert(TABLE_GRADES, null, values);
        if (result != -1) {
            String subjectName = findSubjectNameById(subjectId);
            if (subjectName == null) subjectName = "Предмет";
            insertNotification(studentId, "Новая оценка",
                    subjectName + ": " + formatGradeText(value, gradeType), "NEW_GRADE");
        }
        return result;
    }

    private String formatGradeText(int value, String gradeType) {
        if (gradeType == null) return String.valueOf(value);
        switch (gradeType) {
            case "ABSENT": return "Н (пропуск)";
            case "EXEMPT": return "Б (уважительная причина)";
            case "CREDIT_PASS": return "Зач";
            case "CONTROL": return value + " (Контрольная)";
            case "TEST": return value + " (Тест)";
            case "PRACTICAL": return value + " (Практическая)";
            case "EXAM": return value + " (Экзамен)";
            case "HOMEWORK": return value + " (Домашнее задание)";
            case "ESSAY": return value + " (Сочинение)";
            case "TEST_PREP": return value + " (Подготовка к тесту)";
            case "LAB": return value + " (Лабораторная)";
            default: return String.valueOf(value);
        }
    }

    
    public int deleteGradeById(String gradeId) {
        SQLiteDatabase db = getWritableDatabase();
        if (context != null) {
            ServerSyncManager.gradeDelete(context, gradeId);
        }
        return db.delete(TABLE_GRADES, COLUMN_GRADE_ID + " = ?", new String[]{gradeId});
    }

    
    public int updateGradeValue(String gradeId, int newValue) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_GRADE_VALUE, newValue);
        SQLiteDatabase db = getWritableDatabase();
        int res = db.update(TABLE_GRADES, values, COLUMN_GRADE_ID + " = ?", new String[]{gradeId});
        if (res > 0) pushGradeUpdateIfPossible(gradeId);
        return res;
    }

    public int updateGradeType(String gradeId, String gradeType) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_GRADE_TYPE, gradeType);
        if (gradeType.equals("ABSENT") || gradeType.equals("EXEMPT") || gradeType.equals("CREDIT_PASS")) {
            values.put(COLUMN_GRADE_VALUE, 0);
        }
        SQLiteDatabase db = getWritableDatabase();
        int res = db.update(TABLE_GRADES, values, COLUMN_GRADE_ID + " = ?", new String[]{gradeId});
        if (res > 0) pushGradeUpdateIfPossible(gradeId);
        return res;
    }

    private void pushGradeUpdateIfPossible(String gradeId) {
        if (context == null) return;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query(TABLE_GRADES,
                    new String[]{COLUMN_GRADE_STUDENT_ID, COLUMN_GRADE_SUBJECT_ID, COLUMN_GRADE_TEACHER_ID,
                            COLUMN_GRADE_VALUE, COLUMN_GRADE_TYPE, COLUMN_GRADE_COMMENT, COLUMN_GRADE_LESSON_ID,
                            COLUMN_GRADE_WEIGHT, COLUMN_GRADE_CREATED},
                    COLUMN_GRADE_ID + " = ?",
                    new String[]{gradeId},
                    null, null, null);
            if (!c.moveToFirst()) return;
            Map<String, Object> body = new HashMap<>();
            body.put("studentId", safeApiInt(c.getString(0)));
            body.put("subjectId", safeApiInt(c.getString(1)));
            
            body.put("teacherId", resolveTeacherIdForApi(c.getString(2)));
            body.put("value", c.getInt(3));
            body.put("gradeType", c.getString(4));
            String comment = c.getString(5);
            body.put("comment", comment != null ? comment : "");
            body.put("lessonId", safeApiInt(c.getString(6)));
            body.put("weight", c.isNull(7) ? 1 : c.getInt(7));
            body.put("createdAt", toIsoDateTime(c.getString(8)));
            ServerSyncManager.gradeUpdate(context, gradeId, body);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    private Integer safeApiInt(String id) {
        if (id == null) return null;
        String norm = com.example.eduhub.network.util.ApiMapUtils.normalizeId(id);
        try {
            return Integer.parseInt(norm);
        } catch (Exception e) {
            return null;
        }
    }

    
    private Integer resolveTeacherIdForApi(String teacherIdOrUserId) {
        String resolved = resolveTeacherIdForStorage(teacherIdOrUserId);
        return safeApiInt(resolved);
    }

    
    private String resolveUserIdForStudent(String studentId) {
        if (studentId == null || studentId.isEmpty()) return null;
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.rawQuery("SELECT user_id FROM " + TABLE_STUDENTS + " WHERE id = ? LIMIT 1",
                    new String[]{studentId});
            if (c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    private boolean isServerNumericId(String id) {
        if (id == null || id.isEmpty()) return false;
        try {
            Integer.parseInt(com.example.eduhub.network.util.ApiMapUtils.normalizeId(id));
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    
    private String resolveTeacherIdForStorage(String teacherIdOrUserId) {
        if (teacherIdOrUserId == null || teacherIdOrUserId.isEmpty()) return teacherIdOrUserId;
        
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = null;
        try {
            c = db.rawQuery("SELECT id FROM " + TABLE_TEACHERS + " WHERE id = ? LIMIT 1",
                    new String[]{teacherIdOrUserId});
            if (c.moveToFirst()) return teacherIdOrUserId;
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        
        try {
            c = db.rawQuery("SELECT id FROM " + TABLE_TEACHERS + " WHERE user_id = ? LIMIT 1",
                    new String[]{teacherIdOrUserId});
            if (c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return teacherIdOrUserId;
    }

    public long insertRow(String tableName, ContentValues values) {
        if (TABLE_GRADES.equals(tableName) && values.containsKey(COLUMN_GRADE_TYPE)) {
            values.put(COLUMN_GRADE_TYPE,
                    normalizeGradeTypeForStorage(values.getAsString(COLUMN_GRADE_TYPE)));
        }
        SQLiteDatabase db = getWritableDatabase();
        return db.insertWithOnConflict(tableName, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public long upsertUserFromSync(ContentValues values) {
        SQLiteDatabase db = getWritableDatabase();
        String userId = values.getAsString(COLUMN_USER_ID);
        if (userId == null) {
            return -1;
        }

        String email = values.getAsString(COLUMN_EMAIL);
        values.remove(COLUMN_PASSWORD_HASH);

        String incomingRole = values.getAsString(COLUMN_ROLE);
        if (incomingRole == null || incomingRole.trim().isEmpty()) {
            values.remove(COLUMN_ROLE);
        }

        if (email != null && !email.isEmpty()) {
            Cursor byEmail = db.query(TABLE_USERS, new String[]{COLUMN_USER_ID},
                    COLUMN_EMAIL + " = ?", new String[]{email},
                    null, null, null);
            if (byEmail.moveToFirst()) {
                String existingId = byEmail.getString(0);
                byEmail.close();
                if (!userId.equals(existingId)) {
                    reassignUserPrimaryKey(db, existingId, userId);
                }
                return db.update(TABLE_USERS, values, COLUMN_USER_ID + " = ?", new String[]{userId});
            }
            byEmail.close();
        }

        Cursor cursor = db.query(TABLE_USERS, new String[]{COLUMN_USER_ID},
                COLUMN_USER_ID + " = ?", new String[]{userId},
                null, null, null);
        boolean existsById = cursor.moveToFirst();
        cursor.close();

        if (existsById) {
            return db.update(TABLE_USERS, values, COLUMN_USER_ID + " = ?", new String[]{userId});
        }

        values.put(COLUMN_PASSWORD_HASH, PasswordHasher.hash(UUID.randomUUID().toString()));
        return db.insert(TABLE_USERS, null, values);
    }

    
    private void reassignUserPrimaryKey(SQLiteDatabase db, String oldId, String newId) {
        ContentValues fk = new ContentValues();
        fk.put(COLUMN_USER_ID_FK, newId);
        db.update(TABLE_STUDENTS, fk, COLUMN_USER_ID_FK + " = ?", new String[]{oldId});
        db.update(TABLE_TEACHERS, fk, COLUMN_USER_ID_FK + " = ?", new String[]{oldId});
        ContentValues idCv = new ContentValues();
        idCv.put(COLUMN_USER_ID, newId);
        db.update(TABLE_USERS, idCv, COLUMN_USER_ID + " = ?", new String[]{oldId});
    }

    
    public static int normalizeGroupCourseNumber(Integer apiCourseNumber) {
        if (apiCourseNumber == null) {
            return 1;
        }
        int n = apiCourseNumber;
        if (n >= 7 && n <= 12) {
            return Math.min(5, n - 6);
        }
        if (n < 1) {
            return 1;
        }
        return Math.min(12, n);
    }

    public String getLearningSystem(String userId) {
        if (sharedPreferences == null) return "semester";
        return sharedPreferences.getString("learning_system_" + learningKeyId(userId), "semester");
    }

    public void setLearningSystem(String userId, String system) {
        if (sharedPreferences != null) {
            sharedPreferences.edit().putString("learning_system_" + learningKeyId(userId), system).apply();
        }
    }

    
    private String learningKeyId(String passedId) {
        if (context != null) {
            try {
                String sessionUserId = com.example.eduhub.network.session.UserSessionManager
                        .getInstance(context).getUserId();
                if (sessionUserId != null && !sessionUserId.isEmpty()) {
                    return sessionUserId;
                }
            } catch (Exception ignored) {
            }
        }
        return passedId;
    }

    public Cursor findLessonDaysForGroupSubject(String groupId, String subjectId) {
        SQLiteDatabase db = getReadableDatabase();
        
        
        return db.query(
                TABLE_LESSONS,
                new String[]{COLUMN_LESSON_ID + " AS lesson_id", COLUMN_DAY_OF_WEEK},
                COLUMN_LESSON_GROUP_ID + " = ? AND " + COLUMN_LESSON_SUBJECT_ID + " = ?",
                new String[]{groupId, subjectId},
                null, null,
                COLUMN_DAY_OF_WEEK + " ASC, " + COLUMN_START_TIME + " ASC");
    }

    public Cursor findHomeworkForSubjectGroupByDueDate(String subjectId, String groupId, String dueDate) {
        SQLiteDatabase db = getReadableDatabase();
        return db.query(TABLE_ASSIGNMENTS, null,
                COLUMN_ASSIGNMENT_SUBJECT_ID + " = ? AND " + COLUMN_ASSIGNMENT_GROUP_ID + " = ? AND " + COLUMN_DUE_DATE + " = ?",
                new String[]{subjectId, groupId, dueDate},
                null, null, null);
    }
}



