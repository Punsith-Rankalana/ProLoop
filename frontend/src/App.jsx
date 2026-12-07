import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext'
import ProtectedRoute from './routes/ProtectedRoute'
import RegisterPage from './pages/RegisterPage'
import LoginPage from './pages/LoginPage'
import DashboardPage from './pages/DashboardPage'
import SeekerProfilePage from './pages/SeekerProfilePage'
import CompanyProfilePage from './pages/CompanyProfilePage'
import CreateListingPage from './pages/CreateListingPage'
import MyListingsPage from './pages/MyListingsPage'
import ListingsPage from './pages/ListingsPage'
import MatchesPage from './pages/MatchesPage'
import ChatPage from './pages/ChatPage'
import CvPage from './pages/CvPage'
import ExamGeneratePage from './pages/ExamGeneratePage'
import ListingDetailPage from './pages/ListingDetailPage'
import MatchedCandidatesPage from './pages/MatchedCandidatesPage'
import ListingApplicationsPage from './pages/ListingApplicationsPage'
import MyApplicationsPage from './pages/MyApplicationsPage'
import MyInterviewsPage from './pages/MyInterviewsPage'
import CompanyInterviewsPage from './pages/CompanyInterviewsPage'
import MyRatingsPage from './pages/MyRatingsPage'
import ExamBuilderPage from './pages/ExamBuilderPage'
import TakeExamPage from './pages/TakeExamPage'
import ExamAttemptsPage from './pages/ExamAttemptsPage'
import ExamPreviewPage from './pages/ExamPreviewPage'
import MyExamAttemptsPage from './pages/MyExamAttemptsPage'
import NotificationsPage from './pages/NotificationsPage'
import AdminRoute from './routes/AdminRoute'
import AdminDashboardPage from './pages/admin/AdminDashboardPage'
import AdminUsersPage from './pages/admin/AdminUsersPage'
import AdminListingsPage from './pages/admin/AdminListingsPage'

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/" element={<Navigate to="/login" replace />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/login" element={<LoginPage />} />

          {/* Admin panel */}
          <Route element={<AdminRoute />}>
            <Route path="/admin" element={<AdminDashboardPage />} />
            <Route path="/admin/users" element={<AdminUsersPage />} />
            <Route path="/admin/listings" element={<AdminListingsPage />} />
          </Route>

          {/* Main app */}
          <Route element={<ProtectedRoute />}>
            <Route path="/dashboard" element={<DashboardPage />} />
            <Route path="/profile/seeker" element={<SeekerProfilePage />} />
            <Route path="/profile/company" element={<CompanyProfilePage />} />

            {/* Shared */}
            <Route path="/notifications" element={<NotificationsPage />} />

            {/* Seeker */}
            <Route path="/listings" element={<ListingsPage />} />
            <Route path="/matches" element={<MatchesPage />} />
            <Route path="/chat" element={<ChatPage />} />
            <Route path="/cv" element={<CvPage />} />
            <Route path="/listings/:id" element={<ListingDetailPage />} />
            <Route path="/listings/:listingId/exam" element={<TakeExamPage />} />
            <Route path="/applications/my" element={<MyApplicationsPage />} />
            <Route path="/interviews/my" element={<MyInterviewsPage />} />
            <Route path="/ratings/my" element={<MyRatingsPage />} />
            <Route path="/exams/my" element={<MyExamAttemptsPage />} />

            {/* Company */}
            <Route path="/listings/create" element={<CreateListingPage />} />
            <Route path="/listings/my" element={<MyListingsPage />} />
            <Route path="/listings/:listingId/exam/build" element={<ExamBuilderPage />} />
            <Route path="/listings/:listingId/exam/preview" element={<ExamPreviewPage />} />
            <Route path="/listings/:listingId/exam/generate" element={<ExamGeneratePage />} />
            <Route path="/listings/:listingId/exam/attempts" element={<ExamAttemptsPage />} />
            <Route path="/listings/:id/matches" element={<MatchedCandidatesPage />} />
            <Route path="/listings/:id/applications" element={<ListingApplicationsPage />} />
            <Route path="/interviews/company" element={<CompanyInterviewsPage />} />
          </Route>
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
