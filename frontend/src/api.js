const API = import.meta.env.VITE_API_URL || 'http://localhost:8080';
async function request(path, options = {}) {
  const token = localStorage.getItem('seatsure_token');
  const headers = {'Content-Type':'application/json', ...(token ? {Authorization:`Bearer ${token}`} : {}), ...options.headers};
  const response = await fetch(`${API}${path}`, {...options, headers});
  if (!response.ok) {
    const error = await response.json().catch(() => ({message:`Request failed (${response.status})`}));
    throw new Error(error.message || `Request failed (${response.status})`);
  }
  if (response.status === 204) return null;
  const body = await response.text();
  return body ? JSON.parse(body) : null;
}
export const api = {
  login: (email,password) => request('/auth/login',{method:'POST',body:JSON.stringify({email,password})}),
  register: (name,email,password) => request('/auth/register',{method:'POST',body:JSON.stringify({name,email,password})}),
  movies: () => request('/movies'),
  show: id => request(`/shows/${id}`),
  seats: id => request(`/shows/${id}/seats`),
  hold: (showId,seatIds) => request('/bookings/hold',{method:'POST',body:JSON.stringify({showId,seatIds})}),
  confirm: (showId,holdIds,totalAmount) => request('/bookings/confirm',{method:'POST',headers:{'Idempotency-Key':crypto.randomUUID()},body:JSON.stringify({showId,holdIds,totalAmount})}),
  booking: id => request(`/bookings/${id}`)
};
