import api from '../services/api';
import { getUserId } from './auth';

let cachedProfile = null;
let cachedDashboard = null;
let profileRequest = null;
let dashboardRequest = null;

export async function getUserProfile(forceRefresh = false) {
  const userId = getUserId();
  if (!userId) return null;
  if (cachedProfile && !forceRefresh) return cachedProfile;
  // The answer on its way can be older than the change that forces this refresh, so ask again after it.
  if (profileRequest && forceRefresh) await profileRequest;
  if (!profileRequest) profileRequest = fetchProfile(userId).finally(() => { profileRequest = null; });
  return profileRequest;
}

async function fetchProfile(userId) {
  try {
    const res = await api.get(`/users/${userId}/profile`);
    cachedProfile = res.data;
    try {
      localStorage.setItem(`intellecta_profile_${userId}`, JSON.stringify(res.data));
    } catch (e) {}
  } catch (err) {}
  return cachedProfile;
}

export function setUserProfile(data) {
  if (!data) return;
  cachedProfile = { ...(cachedProfile || {}), ...data };
  const userId = getUserId();
  if (userId) {
    try {
      localStorage.setItem(`intellecta_profile_${userId}`, JSON.stringify(cachedProfile));
    } catch (e) {}
  }
}

export function getInitialProfile() {
  if (cachedProfile) return cachedProfile;
  const userId = getUserId();
  if (userId) {
    try {
      const saved = localStorage.getItem(`intellecta_profile_${userId}`);
      if (saved) {
        cachedProfile = JSON.parse(saved);
        return cachedProfile;
      }
    } catch (e) {}
  }
  return null;
}

export async function getUserDashboard(forceRefresh = false) {
  const userId = getUserId();
  if (!userId) return null;
  if (cachedDashboard && !forceRefresh) return cachedDashboard;
  if (dashboardRequest && forceRefresh) await dashboardRequest;
  if (!dashboardRequest) dashboardRequest = fetchDashboard(userId).finally(() => { dashboardRequest = null; });
  return dashboardRequest;
}

async function fetchDashboard(userId) {
  try {
    const res = await api.get(`/dashboard/user/${userId}`);
    cachedDashboard = res.data;
    try {
      localStorage.setItem(`intellecta_dashboard_${userId}`, JSON.stringify(res.data));
    } catch (e) {}
  } catch (err) {}
  return cachedDashboard;
}

export function getInitialDashboard() {
  if (cachedDashboard) return cachedDashboard;
  const userId = getUserId();
  if (userId) {
    try {
      const saved = localStorage.getItem(`intellecta_dashboard_${userId}`);
      if (saved) {
        cachedDashboard = JSON.parse(saved);
        return cachedDashboard;
      }
    } catch (e) {}
  }
  return null;
}

export function invalidateUserCache() {
  cachedProfile = null;
  cachedDashboard = null;
}
