import React, { createContext, useContext, useEffect, useState } from 'react';
import { api, errorText } from '../services/api';

const Store = createContext(null);
export const useStore = () => useContext(Store);

export function StoreProvider({ children }) {
  const [user, setUser] = useState(undefined);
  const [bag, setBag] = useState(null);
  const [saved, setSaved] = useState([]);
  const [toast, setToast] = useState(null);
  const flash = (message, error = false) => setToast({ message, error });

  function clear() {
    sessionStorage.removeItem('sq-token');
    setUser(null);
    setBag(null);
    setSaved([]);
  }

  useEffect(() => {
    if (!sessionStorage.getItem('sq-token')) {
      setUser(null);
      return;
    }
    api.get('/account').then(({ data }) => setUser(data)).catch(error => {
      clear();
      if (error.response?.status !== 401) flash(errorText(error), true);
    });
  }, []);

  useEffect(() => {
    const interceptor = api.interceptors.response.use(response => response, error => {
      if (error.response?.status === 401 && !error.config?.url?.startsWith('/auth/')) clear();
      return Promise.reject(error);
    });
    return () => api.interceptors.response.eject(interceptor);
  }, []);

  useEffect(() => {
    if (!user) return;
    let current = true;
    Promise.all([api.get('/cart'), api.get('/wishlist')]).then(([cart, wishlist]) => {
      if (current) {
        setBag(cart.data);
        setSaved(wishlist.data);
      }
    }).catch(error => { if (current) flash(errorText(error), true); });
    return () => { current = false; };
  }, [user?.id]);

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(null), 4200);
    return () => clearTimeout(timer);
  }, [toast]);

  async function signIn(path, form) {
    const { data } = await api.post('/auth/' + path, form);
    sessionStorage.setItem('sq-token', data.token);
    setUser(data.user);
    return data.user;
  }

  async function signOut() {
    await api.post('/auth/logout');
    clear();
  }

  async function toggleSaved(id) {
    if (saved.some(item => item.id === id)) {
      await api.delete('/wishlist/' + id);
      setSaved(previous => previous.filter(item => item.id !== id));
      flash('Removed from your wishlist.');
    } else {
      await api.put('/wishlist/' + id);
      await refreshSaved();
      flash('Saved to your wishlist.');
    }
  }

  async function refreshSaved() {
    const { data } = await api.get('/wishlist');
    setSaved(data);
  }

  async function changeBag(method, path, data) {
    const response = await api.request({ method, url: '/cart' + path, data });
    setBag(response.data);
    return response.data;
  }

  return <Store.Provider value={{ user, setUser, bag, setBag, saved, toast, flash, clear, signIn, signOut,
    toggleSaved, refreshSaved, changeBag }}>
    {children}
    {toast && <div className={'notice ' + (toast.error ? 'notice-error' : '')} role={toast.error ? 'alert' : 'status'}>{toast.message}</div>}
  </Store.Provider>;
}

