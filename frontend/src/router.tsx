import { createBrowserRouter, Navigate } from 'react-router';
import Layout from './components/Layout';
import Photos from './components/Photos';
import Admin from './old-pages/Admin';
import AdminChecks from './old-pages/AdminChecks';
import AdminNews from './old-pages/AdminNews';
import AdminPlaces from './old-pages/AdminPlaces';
import AdminReports from './old-pages/AdminReports';
import AdminRequests from './old-pages/AdminRequests';
import AdminUsers from './old-pages/AdminUsers';
import AdminVisits from './old-pages/AdminVisits';
import Been from './old-pages/Been';
import Friends from './old-pages/Friends';
import Help from './old-pages/Help';
import Home from './old-pages/Home';
import Invite, { FriendInvite } from './old-pages/Invite';
import Join from './old-pages/Join';
import LoginDone from './old-pages/LoginDone';
import MapView from './old-pages/MapView';
import MyInfo from './old-pages/MyInfo';
import NotFound from './old-pages/NotFound';
import Notifications from './old-pages/Notifications';
import Privacy from './old-pages/Privacy';
import Records from './old-pages/Records';
import Request from './old-pages/Request';
import Review, { ReviewEdit } from './old-pages/Review';
import Rule from './old-pages/Rule';
import Saved from './old-pages/Saved';
import Search from './old-pages/Search';
import Settlement from './old-pages/Settlement';
import SharedTrip from './old-pages/SharedTrip';
import Terms from './old-pages/Terms';
import Trip from './old-pages/Trip';
import TripLog from './old-pages/TripLog';
import TripForm, { TripEdit } from './old-pages/TripForm';
import Trips from './old-pages/Trips';
import { Place } from './pages/place';
import { Work } from './pages/work';
import { Works } from './pages/works';
import { ANSWERS, TAGS } from './review';

export const router = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { path: '/', element: <Home /> },
      { path: '/works', element: <Works /> },
      { path: '/works/:workId', element: <Work /> },
      { path: '/places/:placeId', element: <Place review={{ answers: ANSWERS, tags: TAGS, Photos }} /> },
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
