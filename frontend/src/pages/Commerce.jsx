import React, { useRef, useState } from 'react';
import { ArrowRight, CheckCircle2, Minus, Plus, Trash2 } from 'lucide-react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Empty, Failure, Picture, ProductCard, RemoteShelf } from '../components/Shop';
import { useStore } from '../context/Store';
import { useRemote } from '../hooks/useRemote';
import { api, date, errorText, money, statusText } from '../services/api';
import { AddressForm, AddressText, fields } from './Account';

function PriceSummary({ bag, children }) {
  return <aside className="surface summary"><h2>Price details</h2>
    <dl>
      <div><dt>Original subtotal</dt><dd>{money(bag.original)}</dd></div>
      <div><dt>Merchandise savings</dt><dd>−{money(bag.merchandiseDiscount)}</dd></div>
      <div><dt>Coupon savings</dt><dd>−{money(bag.couponDiscount)}</dd></div>
      <div><dt>Delivery</dt><dd>{Number(bag.delivery) ? money(bag.delivery) : 'Free'}</dd></div>
      <div className="summary-total"><dt>Total</dt><dd>{money(bag.total)}</dd></div>
    </dl>
    <p className="savings">You save {money(Number(bag.merchandiseDiscount) + Number(bag.couponDiscount))}</p>
    {children}
  </aside>;
}

export function Bag() {
  const { bag, changeBag, refreshSaved, flash } = useStore();
  const [busy, setBusy] = useState(false);
  const [revision, setRevision] = useState(0);
  async function update(method, path, body, message) {
    setBusy(true);
    try {
      await changeBag(method, path, body);
      if (path.endsWith('/wishlist')) await refreshSaved();
      setRevision(value => value + 1);
      if (message) flash(message);
    } catch (error) { flash(errorText(error), true); }
    finally { setBusy(false); }
  }
  return <div className="wrap page">
    <p className="eyebrow">Your selection</p><h1>Shopping bag</h1>
    {!bag ? <p role="status">Loading your bag…</p> : !bag.items.length ?
      <Empty title="Your bag is empty"><Link to="/shop" className="button primary">Explore the collection</Link></Empty> :
      <div className="checkout-grid">
        <div className="bag-items">{bag.items.map(item => <article className="surface bag-item" key={item.variant_id}>
          <Link to={'/product/' + item.product_id}><Picture src={item.image} alt={item.name} /></Link>
          <div><p className="eyebrow">{item.brand}</p><Link to={'/product/' + item.product_id}><h3>{item.name}</h3></Link>
            <p className="muted">{item.size} · {item.color} · {item.available && item.stock >= item.quantity ? 'In stock' : 'Update quantity'}</p>
            <div className="quantity">
              <button className="plain" aria-label="Decrease quantity" disabled={busy || item.quantity <= 1} onClick={() => update('put', '/items/' + item.variant_id, { quantity: item.quantity - 1 })}><Minus size={15} /></button>
              <span>{item.quantity}</span>
              <button className="plain" aria-label="Increase quantity" disabled={busy || !item.available || item.quantity >= Math.min(item.stock, 99)}
                onClick={() => update('put', '/items/' + item.variant_id, { quantity: item.quantity + 1 })}><Plus size={15} /></button>
            </div>
            <div className="action-row bag-actions"><button className="plain text-link" disabled={busy}
              onClick={() => update('post', '/items/' + item.variant_id + '/wishlist', null, 'Moved to your wishlist.')}>Move to wishlist</button>
              <button className="plain text-link" disabled={busy} onClick={() => update('delete', '/items/' + item.variant_id, null, 'Item removed.')}><Trash2 size={14} /> Remove</button></div>
          </div><div className="bag-price"><b>{money(item.price)}</b>{item.original_price > item.price && <><del>{money(item.original_price)}</del><span className="savings">{Math.round(100 * (1 - item.price / item.original_price))}% off</span></>}</div>
        </article>)}</div>
        <PriceSummary bag={bag}>
          <form className="coupon-form" onSubmit={event => {
            event.preventDefault();
            update('put', '/coupon', fields(event.currentTarget), 'Coupon applied.');
          }}><label>Coupon code<input key={bag.coupon || 'empty'} name="code" maxLength="40" required placeholder="Enter code" defaultValue={bag.coupon || ''} /></label>
            <button className="button outline" disabled={busy}>Apply</button></form>
          {bag.coupon && <div className="action-row"><p className="muted">{bag.coupon}{!Number(bag.couponDiscount) && ' · unavailable'}</p>
            <button className="plain text-link" disabled={busy} onClick={() => update('delete', '/coupon')}>Remove coupon</button></div>}
          <Link className="button primary full" to="/checkout">Continue to checkout <ArrowRight size={18} /></Link>
          <Link className="text-link continue" to="/shop">Continue shopping</Link>
        </PriceSummary>
      </div>}
    <RemoteShelf key={revision} title="Complete your look" path="/recommendations/cart" />
    <RemoteShelf title="Recommended for you" path="/recommendations/personalized" />
  </div>;
}

export function Wishlist() {
  const { saved } = useStore();
  return <div className="wrap page"><p className="eyebrow">Saved for later</p><h1>Your wishlist</h1>
    {!saved.length ? <Empty title="No saved styles yet"><Link to="/shop" className="button primary">Find your favourites</Link></Empty> :
      <div className="product-grid wishlist-grid">{saved.map(item => <ProductCard key={item.id} product={item} wishlist />)}</div>}
    {!!saved.length && <RemoteShelf title="Similar products" path={'/recommendations/similar/' + saved[0].id} />}
    <RemoteShelf title="You may also like" path="/recommendations/personalized" />
  </div>;
}

const methodName = { COD: 'Cash on delivery', RAZORPAY: 'Pay online with Razorpay', SANDBOX: 'Simulated payment' };

function requestKey() {
  const values = new Uint32Array(4);
  window.crypto.getRandomValues(values);
  return Array.from(values, value => value.toString(16).padStart(8, '0')).join('');
}

export function Checkout() {
  const { bag, setBag } = useStore();
  const addresses = useRemote('/addresses');
  const methods = useRemote('/orders/methods');
  const [address, setAddress] = useState('');
  const [method, setMethod] = useState('COD');
  const [adding, setAdding] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const selected = address || addresses.data?.[0]?.id;
  const key = useRef(null);
  if (!key.current) key.current = sessionStorage.getItem('sq-order-request') || requestKey();
  const navigate = useNavigate();

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError('');
    sessionStorage.setItem('sq-order-request', key.current);
    try {
      const { data } = await api.post('/orders', { addressId: Number(selected), method },
        { headers: { 'Idempotency-Key': key.current } });
      sessionStorage.removeItem('sq-order-request');
      navigate('/orders/' + data.id + (data.status === 'AWAITING_PAYMENT' ? '/payment' : '?placed=1'), { replace: true });
      api.get('/cart').then(result => setBag(result.data)).catch(() => {});
    } catch (failure) {
      if (failure.response?.status < 500) sessionStorage.removeItem('sq-order-request');
      setError(errorText(failure));
    } finally { setBusy(false); }
  }

  return <div className="wrap page"><p className="eyebrow">Delivery and payment</p><h1>Checkout</h1>
    {bag?.items.length === 0 ? <Empty title="Your bag is empty"><Link to="/orders">Check your order history</Link><Link to="/shop">Continue shopping</Link></Empty> :
      <div className="checkout-grid"><div>
        <section className="surface"><div className="section-heading"><h2>Delivery address</h2>
          <button className="button outline" onClick={() => setAdding(!adding)}>{adding ? 'Close' : 'Add address'}</button></div>
          <Failure error={addresses.error} />
          <div className="address-grid">{addresses.data?.map(item => <label className="address-option" key={item.id}>
            <input type="radio" name="address" checked={Number(selected) === item.id} onChange={() => setAddress(item.id)} />
            <span><AddressText address={item} /></span></label>)}</div>
          {(adding || addresses.data?.length === 0) && <AddressForm onSaved={id => { setAddress(id); setAdding(false); addresses.reload(); }} />}
        </section>
        <form id="checkout" className="surface payment-options" onSubmit={submit}>
          <fieldset><legend>Payment method</legend><Failure error={methods.error} />
            {methods.data?.map(option => <label key={option}><input type="radio" name="method" checked={option === method} onChange={() => setMethod(option)} />
              {methodName[option]}</label>)}
          </fieldset><Failure error={error} />
        </form>
      </div>{bag && <PriceSummary bag={bag}>
        <button className="button primary full" form="checkout" disabled={busy || !selected || !methods.data?.includes(method)}>
          {busy ? 'Placing order…' : 'Place order'} <ArrowRight size={17} /></button>
      </PriceSummary>}</div>}
  </div>;
}

export function Orders() {
  const orders = useRemote('/orders');
  return <div className="wrap page"><p className="eyebrow">Account</p><h1>Your orders</h1><Failure error={orders.error} />
    {orders.pending && <p role="status">Loading orders…</p>}
    {orders.data?.length === 0 && <Empty title="You haven’t placed an order yet"><Link to="/shop" className="button primary">Start shopping</Link></Empty>}
    <div className="order-list">{orders.data?.map(item => <Link className="surface order-row" to={'/orders/' + item.id} key={item.id}>
      <div><strong>{item.number}</strong><p>{date(item.created_at)} · {money(item.total)}</p></div>
      <span className="badge-status">{statusText(item.status)}</span><ArrowRight size={18} /></Link>)}</div>
  </div>;
}

export function Tracking() {
  const { id } = useParams();
  const order = useRemote('/orders/' + id);
  const { flash } = useStore();
  const [busy, setBusy] = useState(false);
  const data = order.data;
  async function cancel() {
    setBusy(true);
    try { await api.post('/orders/' + id + '/cancel'); order.reload(); flash('Order cancelled.'); }
    catch (failure) { flash(errorText(failure), true); }
    finally { setBusy(false); }
  }
  const placed = new URLSearchParams(window.location.search).has('placed');
  return <div className="wrap page"><div className="crumb"><Link to="/orders">Order history</Link> / Tracking</div>
    <h1>{placed && data?.status === 'PLACED' ? 'Order confirmed' : 'Track your order'}</h1>
    <Failure error={order.error} />{order.pending && <p role="status">Loading order…</p>}
    {data && <div className="checkout-grid"><div>
      <section className="surface"><div className="section-heading"><h2>{statusText(data.status)}</h2><span className="badge-status">{statusText(data.payment_status)}</span></div>
        <p>Order <b>{data.number}</b></p><p>Placed {date(data.created_at)}</p>
        {!['AWAITING_PAYMENT', 'CANCELLED', 'DELIVERED'].includes(data.status) && <p>Estimated delivery {date(data.estimated_delivery)}</p>}
        <ol className="timeline">{data.timeline.map((event, index) => <li key={index}><CheckCircle2 size={21} /><span><b>{statusText(event.status)}</b><small>{date(event.created_at)}</small></span></li>)}</ol>
        <div className="action-row">{data.status === 'AWAITING_PAYMENT' && <Link className="button primary" to={'/orders/' + id + '/payment'}>Pay now</Link>}
          {['AWAITING_PAYMENT', 'PLACED', 'CONFIRMED', 'PACKED'].includes(data.status) && <button disabled={busy} className="button outline" onClick={cancel}>Cancel order</button>}</div>
      </section>
      <section className="surface delivery-address"><h2>Delivery address</h2><p>{data.address_snapshot}</p></section></div>
      <aside className="surface summary"><h2>Items and payment</h2>
        {data.items.map(item => <div className="summary-item" key={item.sku}><Link to={'/product/' + item.product_id}>{item.name}</Link>
          <p>{item.size} · {item.color} · Qty {item.quantity} · {money(item.price)}</p></div>)}
        <p>{methodName[data.method]} · {statusText(data.payment_status)}</p>
        {data.transaction_id && <p>Transaction {data.transaction_id}</p>}{data.refund_id && <p>Refund {data.refund_id}</p>}
        <strong>{money(data.total)}</strong>
      </aside>
    </div>}
  </div>;
}

let razorpay;
function loadRazorpay() {
  if (window.Razorpay) return Promise.resolve();
  if (!razorpay) razorpay = new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.onload = resolve;
    script.onerror = () => { razorpay = null; script.remove(); reject(new Error('Gateway failed to load')); };
    document.head.append(script);
  });
  return razorpay;
}

export function Payment() {
  const { id } = useParams();
  const order = useRemote('/orders/' + id);
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const complete = () => navigate('/orders/' + id + '?placed=1', { replace: true });
  async function pay() {
    setBusy(true);
    setError('');
    try {
      if (order.data.method === 'SANDBOX') {
        await api.post('/payments/' + id + '/sandbox');
        complete();
      } else {
        await loadRazorpay();
        const { data } = await api.post('/payments/' + id + '/start');
        const gateway = new window.Razorpay({ ...data, name: 'StyleSquare',
          handler: async result => {
            try {
              await api.post('/payments/' + id + '/verify', { paymentId: result.razorpay_payment_id, signature: result.razorpay_signature });
              complete();
            } catch (failure) { setError(errorText(failure)); setBusy(false); }
          },
          modal: { ondismiss: () => setBusy(false) }
        });
        gateway.on('payment.failed', () => { setError('Payment failed. Try again from your order.'); setBusy(false); });
        gateway.open();
        return;
      }
    } catch (failure) { setError(errorText(failure)); }
    setBusy(false);
  }
  return <div className="wrap page auth-page"><section className="surface auth-box"><h1>Payment</h1>
    <Failure error={error || order.error} />{order.pending && <p role="status">Loading payment…</p>}
    {order.data && <><p>{order.data.number}</p><p className="detail-price">{money(order.data.total)}</p>
      <p>{methodName[order.data.method]}</p>
      {order.data.method === 'SANDBOX' && <p className="muted">Test checkout. No money will be charged.</p>}
      {order.data.status === 'AWAITING_PAYMENT' && <button className="button primary" disabled={busy} onClick={pay}>{busy ? 'Opening checkout…' : order.data.method === 'SANDBOX' ? 'Complete test payment' : 'Pay securely'}</button>}
      <Link className="text-link continue" to={'/orders/' + id}>Go to order details</Link></>}
  </section></div>;
}

