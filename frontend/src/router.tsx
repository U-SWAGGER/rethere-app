import { createBrowserRouter, Navigate } from 'react-router';
import Layout from './components/Layout';
import Admin from './old-pages/Admin';
import AdminChecks from './old-pages/AdminChecks';
import AdminNews from './old-pages/AdminNews';
import AdminPlaces from './old-pages/AdminPlaces';
import AdminReports from './old-pages/AdminReports';
import AdminRequests from './old-pages/AdminRequests';
import AdminUsers from './old-pages/AdminUsers';
import AdminVisits from './old-pages/AdminVisits';
import { Friends } from './pages/friends';
import { Help } from './pages/help';
import { Home } from './pages/home';
import { Join } from './pages/join';
import { LoginDone } from './pages/login-done';
import { MapView } from './pages/map';
import { MyInfo } from './pages/my-info';
import { Notifications } from './pages/notifications';
import { Place } from './pages/place';
import { Privacy } from './pages/privacy';
import { Been, Records, Saved, Trips } from './pages/records';
import { Request } from './pages/request';
import { Review, ReviewEdit } from './pages/review';
import { Rule } from './pages/rule';
import { Search } from './pages/search';
import { Settlement } from './pages/settlement';
import { Terms } from './pages/terms';
import { TripEdit, TripNew } from './pages/trip/form';
import { Invite, OldInvite } from './pages/trip/invite';
import { Pamphlet } from './pages/trip/pamphlet';
import { Trip } from './pages/trip/plan';
import { SharedTrip } from './pages/trip/shared-trip';
import { TripLog } from './pages/trip-log';
import { Work } from './pages/work';
import { Works } from './pages/works';
import { NotFound } from './shared/ui';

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
      { path: '/trips/new', element: <TripNew /> },
      { path: '/trips/:tripId', element: <Trip /> },
      { path: '/trips/:tripId/edit', element: <TripEdit /> },
      { path: '/trips/:tripId/pamphlet', element: <Pamphlet /> },
      { path: '/trips/:tripId/settlement', element: <Settlement /> },
      { path: '/trips/:tripId/invite', element: <Invite /> },
      { path: '/shared/:key', element: <SharedTrip /> },
      { path: '/invites/:key', element: <OldInvite /> },
      { path: '/logs/:key', element: <TripLog /> },

      { path: '/search', element: <Search /> },
      { path: '/rule', element: <Rule /> },
      { path: '/request', element: <Request /> },
      { path: '/help', element: <Help /> },
      { path: '/terms', element: <Terms /> },
      { path: '/privacy', element: <Privacy /> },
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
          { path: 'news', element: <AdminNews /> },
          { path: 'visits', element: <AdminVisits /> },
        ],
      },

      { path: '*', element: <NotFound /> },
    ],
  },
]);
