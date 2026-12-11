import React, { useEffect } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Link, Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import 'bootstrap/dist/css/bootstrap.min.css';
import './styles/shop.css';
import { StoreProvider, useStore } from './context/Store';
import { Storefront } from './layouts/Storefront';
import { Home, Listing, ProductPage } from './pages/Catalog';
import { Authentication, Profile } from './pages/Account';
import { Bag, Checkout, Orders, Payment, Tracking, Wishlist } from './pages/Commerce';
import { Admin } from './pages/Admin';

function Protected({ admin = false }) {
  const { user } = useStore();
  const location = useLocation();
  if (user === undefined) return <div className="wrap page" role="status">Loading your account…</div>;
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  if (admin && !user.roles.includes('ADMIN')) return <div className="wrap page"><h1>Access restricted</h1><Link to="/">Back to StyleSquare</Link></div>;
  return <Outlet />;
}

function App() {
  const { pathname } = useLocation();
  useEffect(() => { window.scrollTo(0, 0); }, [pathname]);
  return <Routes><Route element={<Storefront />}>
    <Route index element={<Home />} />
    <Route path="shop" element={<Listing />} />
    <Route path="product/:id" element={<ProductPage />} />
    {['login', 'register', 'forgot', 'reset'].map(mode => <Route key={mode} path={mode} element={<Authentication key={mode} mode={mode} />} />)}
    <Route element={<Protected />}>
      <Route path="profile" element={<Profile />} />
      <Route path="bag" element={<Bag />} />
      <Route path="wishlist" element={<Wishlist />} />
      <Route path="checkout" element={<Checkout />} />
      <Route path="orders" element={<Orders />} />
      <Route path="orders/:id" element={<Tracking />} />
      <Route path="orders/:id/payment" element={<Payment />} />
    </Route>
    <Route element={<Protected admin />}><Route path="admin" element={<Admin />} /></Route>
    <Route path="*" element={<div className="wrap page"><h1>Page unavailable</h1><Link to="/">Back to StyleSquare</Link></div>} />
  </Route></Routes>;
}

createRoot(document.getElementById('root')).render(<BrowserRouter><StoreProvider><App /></StoreProvider></BrowserRouter>);

