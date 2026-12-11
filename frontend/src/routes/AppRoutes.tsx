import { Route, Routes } from 'react-router-dom'
import DashboardLayout from '@/components/layout/DashboardLayout'
import Home from '@/pages/shared/Home'
import Login from '@/pages/auth/Login'
import NotFound from '@/pages/shared/NotFound'
import Register from '@/pages/auth/Register'
import AssignmentDetails from '@/pages/student/AssignmentDetails'
import ClassroomDetails from '@/pages/student/ClassroomDetails'
import MyClassrooms from '@/pages/student/MyClassrooms'
import MySubmissions from '@/pages/student/MySubmissions'
import Profile from '@/pages/shared/Profile'
import StudentAssignments from '@/pages/student/StudentAssignments'
import StudentDashboard from '@/pages/student/StudentDashboard'
import StudyPlanner from '@/pages/student/StudyPlanner'
import StudyTasks from '@/pages/student/StudyTasks'
import AssignmentSubmissions from '@/pages/teacher/AssignmentSubmissions'
import TeacherClassroomDetails from '@/pages/teacher/ClassroomDetails'
import CreateAssignment from '@/pages/teacher/CreateAssignment'
import GradeSubmission from '@/pages/teacher/GradeSubmission'
import ManageAssignments from '@/pages/teacher/ManageAssignments'
import TeacherClassrooms from '@/pages/teacher/TeacherClassrooms'
import TeacherDashboard from '@/pages/teacher/TeacherDashboard'
import TeacherGrading from '@/pages/teacher/TeacherGrading'
import TeacherSubmissions from '@/pages/teacher/TeacherSubmissions'
import ProtectedRoute from './ProtectedRoute'
import RoleBasedRoute from './RoleBasedRoute'

/**
 * Route table.
 *
 * Public  → `/`, `/login`, `/register`
 * Private → `/student/*` (STUDENT only) and `/teacher/*` (TEACHER only),
 *           all rendered inside `DashboardLayout` (sidebar + header + drawer).
 * `*`     → NotFound
 *
 * `ProtectedRoute` as a layout route renders `<Outlet/>`; `RoleBasedRoute`
 * guards each branch and redirects a signed-in user to their own home when
 * they open the other role's area — so the layout always renders with a
 * role the guard has already approved.
 */
export default function AppRoutes() {
  return (
    <Routes>
      {/* Public */}
      <Route path="/" element={<Home />} />
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />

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
              <ManageAssignments />
            </RoleBasedRoute>
          }
        />
        <Route
          path="/teacher/assignments/new"
          element={
            <RoleBasedRoute role="TEACHER">
              <CreateAssignment />
            </RoleBasedRoute>
          }
        />
        <Route
          path="/teacher/assignments/:assignmentId/edit"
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
      </Route>

      {/* Catch-all */}
      <Route path="*" element={<NotFound />} />
    </Routes>
  )
}
