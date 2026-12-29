import { createBrowserRouter, Navigate } from 'react-router';
import Layout from './components/Layout';
import Admin from './pages/Admin';
import AdminChecks from './pages/AdminChecks';
import AdminPlaces from './pages/AdminPlaces';
import AdminReports from './pages/AdminReports';
import AdminRequests from './pages/AdminRequests';
import AdminUsers from './pages/AdminUsers';
import Been from './pages/Been';
import Friends from './pages/Friends';
import Help from './pages/Help';
import Home from './pages/Home';
import Invite, { FriendInvite } from './pages/Invite';
import Join from './pages/Join';
import LoginDone from './pages/LoginDone';
import MapView from './pages/MapView';
import MyInfo from './pages/MyInfo';
import NotFound from './pages/NotFound';
import Notifications from './pages/Notifications';
import Place from './pages/Place';
import Preparing from './pages/Preparing';
import Request from './pages/Request';
import Records from './pages/Records';
import Review, { ReviewEdit } from './pages/Review';
import Rule from './pages/Rule';
import Saved from './pages/Saved';
import Search from './pages/Search';
import Settlement from './pages/Settlement';
import SharedTrip from './pages/SharedTrip';
import Trip from './pages/Trip';
import TripLog from './pages/TripLog';
import TripForm, { TripEdit } from './pages/TripForm';
import Trips from './pages/Trips';
import Work from './pages/Work';
import Works from './pages/Works';

export const router = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { path: '/', element: <Home /> },
      { path: '/works', element: <Works /> },
      { path: '/works/:workId', element: <Work /> },
      { path: '/places/:placeId', element: <Place /> },
      { path: '/places/:placeId/review', element: <Review /> },
      { path: '/reviews/:reviewId/edit', element: <ReviewEdit /> },
      { path: '/map', element: <MapView /> },
      { path: '/join', element: <Join /> },
      { path: '/login/done', element: <LoginDone /> },
      { path: '/me', element: <MyInfo /> },
      { path: '/friends', element: <Friends /> },
      { path: '/notifications', element: <Notifications /> },
      {
        path: '/records',
        element: <Records />,
        children: [
          { index: true, element: <Been /> },
          { path: 'saved', element: <Saved /> },
          { path: 'trips', element: <Trips /> },
        ],
      },
      { path: '/trips/new', element: <TripForm /> },
      { path: '/trips/:tripId', element: <Trip /> },
      { path: '/trips/:tripId/edit', element: <TripEdit /> },
      { path: '/trips/:tripId/settlement', element: <Settlement /> },
      { path: '/trips/:tripId/invite', element: <FriendInvite /> },
      { path: '/shared/:key', element: <SharedTrip /> },
      { path: '/invites/:key', element: <Invite /> },
      { path: '/logs/:key', element: <TripLog /> },

      { path: '/search', element: <Search /> },
      { path: '/rule', element: <Rule /> },
      { path: '/request', element: <Request /> },
      { path: '/help', element: <Help /> },
      {
        path: '/admin',
        element: <Admin />,
        children: [
          { index: true, element: <Navigate to="/admin/checks" replace /> },
          { path: 'checks', element: <AdminChecks /> },
          { path: 'reports', element: <AdminReports key="reviews" kind="reviews" /> },
          { path: 'fixes', element: <AdminReports key="fixes" kind="fixes" /> },
          { path: 'requests', element: <AdminRequests /> },
          { path: 'places', element: <AdminPlaces /> },
          { path: 'users', element: <AdminUsers /> },
        ],
      },

      // 머리말과 꼬리말에 있지만 아직 만들지 않은 화면. 만들 때 하나씩 바꾼다
      { path: '/terms', element: <Preparing title="이용약관" /> },
      { path: '/privacy', element: <Preparing title="개인정보처리방침" /> },

      { path: '*', element: <NotFound /> },
    ],
  },
]);
