import React, { useState } from 'react';
import { Heart, ShoppingBag, ArrowUpRight } from 'lucide-react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useStore } from '../context/Store';
import { useRemote } from '../hooks/useRemote';
import { errorText, money } from '../services/api';

export function Picture({ src, alt, ...props }) {
  return <img src={src || '/placeholder.svg'} alt={alt} loading="lazy" onError={event => {
    if (!event.currentTarget.src.endsWith('/placeholder.svg')) event.currentTarget.src = '/placeholder.svg';
  }} {...props} />;
}

export function Save({ product, labelled = false }) {
  const { user, saved, toggleSaved, flash } = useStore();
  const navigate = useNavigate();
  const location = useLocation();
  const [busy, setBusy] = useState(false);
  const active = saved.some(item => item.id === product.id);
  async function toggle() {
    if (!user) return navigate('/login', { state: { from: location.pathname + location.search } });
    setBusy(true);
    try { await toggleSaved(product.id); }
    catch (error) { flash(errorText(error), true); }
    finally { setBusy(false); }
  }
  return <button type="button" disabled={busy} onClick={toggle} aria-pressed={active}
    aria-label={active ? 'Remove from wishlist' : 'Save to wishlist'} className={labelled ? 'button outline' : 'save-icon'}>
    <Heart size={19} fill={active ? 'currentColor' : 'none'} /> {labelled && (active ? 'Saved' : 'Wishlist')}
  </button>;
}

export function ProductCard({ product, wishlist = false }) {
  return <article className="product-card">
    <div className="product-photo">
      <Link to={'/product/' + product.id} aria-label={'View ' + product.name}><Picture src={product.image} alt={product.name} /></Link>
      <Save product={product} />
      {product.discount > 0 && <span className="sale">−{product.discount}%</span>}
    </div>
    <div className="product-meta">
      <div><span className="brand-caption">{product.brand}</span><Link className="product-name" to={'/product/' + product.id}>{product.name}</Link></div>
      <span className="card-price">{money(product.price)} {product.original_price > product.price && <del>{money(product.original_price)}</del>}</span>
    </div>
    <Link className="quick-link" to={'/product/' + product.id + (wishlist ? '?wishlist=1' : '')}>
      <ShoppingBag size={14} /> {wishlist ? 'Move to bag' : 'Choose options'}
    </Link>
  </article>;
}

export function Skeleton({ count = 4 }) {
  return <div className="product-grid skeleton-grid" aria-label="Loading products" role="status">
    {Array.from({ length: count }, (_, index) => <div className="skeleton" key={index} />)}
  </div>;
}

export function Shelf({ title, items, to, loading = false, error = '', eyebrow }) {
  if (!loading && !error && !items?.length) return null;
  return <section className="shelf">
    <div className="section-heading">
      <div>{eyebrow && <p className="eyebrow">{eyebrow}</p>}<h2>{title}</h2></div>
      {to && <Link className="text-link" to={to}>View all <ArrowUpRight size={16} /></Link>}
    </div>
    {error ? <p className="error" role="alert">{error}</p> : loading ? <Skeleton /> :
      <div className="product-rail">{items?.map(item => <ProductCard product={item} key={item.id} />)}</div>}
  </section>;
}

export function RemoteShelf({ path, ...props }) {
  const { data, pending, error } = useRemote(path);
  return <Shelf {...props} items={data?.items || data} loading={pending} error={error} />;
}

export function Empty({ title, children }) {
  return <div className="empty-state"><ShoppingBag strokeWidth={1} size={50} /><h2>{title}</h2>{children}</div>;
}

export function Failure({ error }) {
  return error && <p className="error" role="alert">{error}</p>;
}

