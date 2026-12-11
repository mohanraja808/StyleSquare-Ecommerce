import React, { useState } from 'react';
import { ArrowRight, Heart, Menu, Search, ShoppingBag, UserRound, X } from 'lucide-react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useStore } from '../context/Store';

export const departments = ['Women', 'Men', 'Kids', 'Beauty', 'Home & Living'];
export const categoryUrl = category => '/shop?' + new URLSearchParams({ category });

export function Logo() {
  return <Link to="/" className="logo"><span className="logo-mark"><span /><span /><span /><span /></span>style<span>square</span></Link>;
}

export function Storefront() {
  const { user, bag } = useStore();
  const [query, setQuery] = useState('');
  const [open, setOpen] = useState(false);
  const navigate = useNavigate();
  function search(event) {
    event.preventDefault();
    navigate('/shop?' + new URLSearchParams({ q: query.trim() }));
    setOpen(false);
  }
  return <>
    <div className="announcement">Free standard delivery on orders of ₹1,499 and up. <Link to="/shop">Shop now <ArrowRight size={12} /></Link></div>
    <header className="topbar">
      <div className="nav-inner">
        <button className="plain mobile-toggle" aria-label="Toggle navigation" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? <X /> : <Menu />}</button>
        <Logo />
        <nav aria-label="Departments" className={open ? 'departments nav-open' : 'departments'}>
          {departments.map(category => <Link key={category} to={categoryUrl(category)} onClick={() => setOpen(false)}>{category}</Link>)}
        </nav>
        <form className="search" onSubmit={search}><button className="plain" aria-label="Search"><Search size={18} /></button>
          <input aria-label="Search products, brands and categories" placeholder="Search styles, brands and more" value={query} onChange={event => setQuery(event.target.value)} /></form>
        <div className="nav-actions">
          <NavLink aria-label="Profile" to={user ? '/profile' : '/login'}><UserRound size={21} /><small>Profile</small></NavLink>
          <NavLink aria-label="Wishlist" to="/wishlist"><Heart size={21} /><small>Wishlist</small></NavLink>
          <NavLink aria-label={'Bag with ' + (bag?.count || 0) + ' items'} to="/bag"><ShoppingBag size={21} /><small>Bag</small>
            {!!bag?.count && <b className="bag-count">{bag.count}</b>}</NavLink>
        </div>
      </div>
    </header>
    <main><Outlet /></main>
    <footer>
      <div className="footer-inner wrap"><div><Logo /><p>Everyday fashion, thoughtfully edited.</p></div>
        <div><h3>Explore</h3>{departments.map(category => <Link key={category} to={categoryUrl(category)}>{category}</Link>)}</div>
        <div><h3>Your account</h3><Link to="/profile">Profile</Link><Link to="/orders">Order history</Link><Link to="/wishlist">Wishlist</Link>
          {user?.roles.includes('ADMIN') && <Link to="/admin">Store admin</Link>}</div>
      </div>
      <div className="copyright wrap">© {new Date().getFullYear()} StyleSquare</div>
    </footer>
  </>;
}

