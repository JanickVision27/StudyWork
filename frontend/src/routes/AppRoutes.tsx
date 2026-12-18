import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import Loader from "@/components/common/Loader";
import DashboardLayout from "@/components/layout/DashboardLayout";
import NotFound from "@/pages/shared/NotFound";
import ProtectedRoute from "./ProtectedRoute";
import RoleBasedRoute from "./RoleBasedRoute";

/**
 * Every screen behind the shell is code-split: `vite build` reported a single
 * ~1.16 MB chunk (recharts + forms + the whole page tree) over the 500 kB
 * budget. `DashboardLayout`, the guards and `NotFound` stay eager so the
 * authenticated chrome and the catch-all render without a round trip.
 */
const Home = lazy(() => import("@/pages/shared/Home"));
const Login = lazy(() => import("@/pages/auth/Login"));
const AdminLogin = lazy(() => import("@/pages/admin/AdminLogin"));
const Register = lazy(() => import("@/pages/auth/Register"));
const VerifyOtp = lazy(() => import("@/pages/auth/VerifyOtp"));
const ApprovalPending = lazy(() => import("@/pages/auth/ApprovalPending"));
const ForgotPassword = lazy(() => import("@/pages/auth/ForgotPassword"));
const Profile = lazy(() => import("@/pages/shared/Profile"));
const AdminDashboard = lazy(() => import("@/pages/admin/AdminDashboard"));
const AssignmentDetails = lazy(
  () => import("@/pages/student/AssignmentDetails"),
);
const ClassroomDetails = lazy(() => import("@/pages/student/ClassroomDetails"));
const MyClassrooms = lazy(() => import("@/pages/student/MyClassrooms"));
const MySubmissions = lazy(() => import("@/pages/student/MySubmissions"));
const StudentAssignments = lazy(
  () => import("@/pages/student/StudentAssignments"),
);
const StudentDashboard = lazy(() => import("@/pages/student/StudentDashboard"));
const StudyPlanner = lazy(() => import("@/pages/student/StudyPlanner"));
const StudyCalendar = lazy(() => import("@/pages/student/StudyCalendar"));
const StudyTasks = lazy(() => import("@/pages/student/StudyTasks"));
const AssignmentSubmissions = lazy(
  () => import("@/pages/teacher/AssignmentSubmissions"),
);
const TeacherClassroomDetails = lazy(
  () => import("@/pages/teacher/ClassroomDetails"),
);
const CreateAssignment = lazy(() => import("@/pages/teacher/CreateAssignment"));
const GradeSubmission = lazy(() => import("@/pages/teacher/GradeSubmission"));
const TeacherClassrooms = lazy(
  () => import("@/pages/teacher/TeacherClassrooms"),
);
const TeacherDashboard = lazy(() => import("@/pages/teacher/TeacherDashboard"));
const TeacherGrading = lazy(() => import("@/pages/teacher/TeacherGrading"));
const TeacherSubmissions = lazy(
  () => import("@/pages/teacher/TeacherSubmissions"),
);

/**
 * Route table.
 *
 * Public  → `/`, `/login`, `/admin/login`, `/register`, `/verify-otp`,
 *           `/forgot-password`, `/approval-pending`
 * Private → `/student/*` (STUDENT only), `/teacher/*` (TEACHER only), and
 *           `/admin/*` (ADMIN only), all rendered inside `DashboardLayout`.
 * `*`     → NotFound
 *
 * `ProtectedRoute` as a layout route renders `<Outlet/>`; `RoleBasedRoute`
 * guards each branch and redirects a signed-in user to their own home when
 * they open the other role's area — so the layout always renders with a
 * role the guard has already approved.
 */
export default function AppRoutes() {
  return (
    <Suspense fallback={<Loader full label="Loading" />}>
      <Routes>
        {/* Public */}
        <Route path="/" element={<Home />} />
        <Route path="/login" element={<Login />} />
        <Route path="/admin/login" element={<AdminLogin />} />
        <Route path="/register" element={<Register />} />
        <Route path="/verify-otp" element={<VerifyOtp />} />
        <Route path="/approval-pending" element={<ApprovalPending />} />
        <Route path="/forgot-password" element={<ForgotPassword />} />

        {/* Authenticated shell — one layout wraps both role groups. */}
        <Route
          element={
            <ProtectedRoute>
              <DashboardLayout />
            </ProtectedRoute>
          }
        >
          {/* Student */}
          <Route
            path="/student"
            element={
              <RoleBasedRoute role="STUDENT">
                <StudentDashboard />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/classrooms"
            element={
              <RoleBasedRoute role="STUDENT">
                <MyClassrooms />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/classrooms/:id"
            element={
              <RoleBasedRoute role="STUDENT">
                <ClassroomDetails />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/assignments"
            element={
              <RoleBasedRoute role="STUDENT">
                <StudentAssignments />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/assignments/:id"
            element={
              <RoleBasedRoute role="STUDENT">
                <AssignmentDetails />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/tasks"
            element={
              <RoleBasedRoute role="STUDENT">
                <StudyTasks />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/plans"
            element={
              <RoleBasedRoute role="STUDENT">
                <StudyPlanner />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/calendar"
            element={
              <RoleBasedRoute role="STUDENT">
                <StudyCalendar />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/submissions"
            element={
              <RoleBasedRoute role="STUDENT">
                <MySubmissions />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/student/profile"
            element={
              <RoleBasedRoute role="STUDENT">
                <Profile />
              </RoleBasedRoute>
            }
          />

          {/* Teacher */}
          <Route
            path="/teacher"
            element={
              <RoleBasedRoute role="TEACHER">
                <TeacherDashboard />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/classrooms"
            element={
              <RoleBasedRoute role="TEACHER">
                <TeacherClassrooms />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/classrooms/:id"
            element={
              <RoleBasedRoute role="TEACHER">
                <TeacherClassroomDetails />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/assignments"
            element={
              <RoleBasedRoute role="TEACHER">
                <Navigate to="/teacher/classrooms" replace />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/classrooms/:classroomId/assignments/new"
            element={
              <RoleBasedRoute role="TEACHER">
                <CreateAssignment />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/classrooms/:classroomId/assignments/:assignmentId/edit"
            element={
              <RoleBasedRoute role="TEACHER">
                <CreateAssignment />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/assignments/:assignmentId/submissions"
            element={
              <RoleBasedRoute role="TEACHER">
                <AssignmentSubmissions />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/submissions"
            element={
              <RoleBasedRoute role="TEACHER">
                <TeacherSubmissions />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/grading"
            element={
              <RoleBasedRoute role="TEACHER">
                <TeacherGrading />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/grading/:submissionId"
            element={
              <RoleBasedRoute role="TEACHER">
                <GradeSubmission />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/teacher/profile"
            element={
              <RoleBasedRoute role="TEACHER">
                <Profile />
              </RoleBasedRoute>
            }
          />

          {/* Global administrator */}
          <Route
            path="/admin"
            element={
              <RoleBasedRoute role="ADMIN">
                <AdminDashboard />
              </RoleBasedRoute>
            }
          />
          <Route
            path="/admin/profile"
            element={
              <RoleBasedRoute role="ADMIN">
                <Profile />
              </RoleBasedRoute>
            }
          />
        </Route>

        {/* Catch-all */}
        <Route path="*" element={<NotFound />} />
      </Routes>
    </Suspense>
  );
}
