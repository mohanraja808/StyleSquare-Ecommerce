import React, { useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { Failure } from '../components/Shop';
import { useStore } from '../context/Store';
import { useRemote } from '../hooks/useRemote';
import { api, errorText } from '../services/api';

export const fields = form => Object.fromEntries(new FormData(form));

export function Authentication({ mode }) {
  const { signIn, flash } = useStore();
  const location = useLocation();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const title = { login: 'Welcome back', register: 'Create your account', forgot: 'Reset your password', reset: 'Choose a new password' }[mode];
  async function submit(event) {
    event.preventDefault();
    const body = fields(event.currentTarget);
    setError('');
    setBusy(true);
    try {
      if (mode === 'register' || mode === 'login') {
        await signIn(mode, body);
        const from = location.state?.from;
        navigate(typeof from === 'string' && /^\/(?!\/)/.test(from) ? from : '/', { replace: true });
      } else {
        if (mode === 'reset') body.token = params.get('token') || '';
        await api.post('/auth/' + mode, body);
        flash(mode === 'forgot' ? 'If an account exists, a reset link will be sent.' : 'Password updated.');
        navigate('/login');
      }
    } catch (failure) { setError(errorText(failure)); }
    finally { setBusy(false); }
  }
  return <div className="wrap page auth-page">
    <div className="surface auth-box">
      <p className="eyebrow">Your StyleSquare account</p>
      <h1>{title}</h1>
      <Failure error={error} />
      <form onSubmit={submit} className="form-stack">
        {mode === 'register' && <label>Full name<input name="name" required maxLength="120" autoComplete="name" /></label>}
        {mode !== 'reset' && <label>Email address<input name="email" type="email" required maxLength="254" autoComplete="email" /></label>}
        {mode !== 'forgot' && <label>{mode === 'reset' ? 'New password' : 'Password'}
          <input name="password" type="password" autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
            required minLength={mode === 'login' ? 1 : 10} maxLength="72" /></label>}
        <button className="button primary" disabled={busy}>{busy ? 'Please wait…' : { login: 'Sign in', register: 'Create account', forgot: 'Send reset link', reset: 'Update password' }[mode]}</button>
      </form>
      <div className="auth-links">
        {mode === 'login' ? <><Link to="/register" state={location.state}>Create an account</Link><Link to="/forgot">Forgot password?</Link></> : <Link to="/login" state={location.state}>Back to sign in</Link>}
      </div>
    </div>
  </div>;
}

const addressFields = [
  ['recipient', 'Recipient', 'name', 120], ['phone', 'Phone', 'tel', 20], ['line', 'Street address', 'street-address', 255],
  ['city', 'City', 'address-level2', 100], ['state', 'State', 'address-level1', 100], ['postal', 'Postal code', 'postal-code', 12]
];

export function AddressForm({ value, onSaved, onCancel }) {
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function submit(event) {
    event.preventDefault();
    setError('');
    setBusy(true);
    try {
      const body = fields(event.currentTarget);
      const result = value?.id ? await api.put('/addresses/' + value.id, body) : await api.post('/addresses', body);
      onSaved(value?.id || result.data.id);
    } catch (failure) { setError(errorText(failure)); }
    finally { setBusy(false); }
  }
  return <form className="form-stack address-form" onSubmit={submit}>
    <Failure error={error} />
    <div className="form-grid">{addressFields.map(([name, label, autocomplete, max]) => <label key={name}>
      {label}<input name={name} required maxLength={max} defaultValue={value?.[name]} autoComplete={autocomplete}
        type={name === 'phone' ? 'tel' : 'text'} /></label>)}</div>
    <div className="action-row"><button className="button primary" disabled={busy}>Save address</button>
      {onCancel && <button type="button" className="button outline" onClick={onCancel}>Cancel</button>}</div>
  </form>;
}

export function AddressText({ address }) {
  return <><b>{address.recipient}</b><p>{address.line}<br />{address.city}, {address.state} {address.postal}<br />{address.phone}</p></>;
}

export function Profile() {
  const { user, setUser, clear, signOut, flash } = useStore();
  const addresses = useRemote('/addresses');
  const [editing, setEditing] = useState(null);
  const [busy, setBusy] = useState(false);
  const navigate = useNavigate();
  async function action(callback) {
    setBusy(true);
    try { await callback(); }
    catch (error) { flash(errorText(error), true); }
    finally { setBusy(false); }
  }
  return <div className="wrap page">
    <div className="section-heading"><div><p className="eyebrow">Account</p><h1>Hello, {user.name}</h1></div>
      <button className="button outline" disabled={busy} onClick={() => action(async () => { await signOut(); window.location.replace('/'); })}>Sign out</button></div>
    <div className="account-grid">
      <section className="surface"><h2>Personal information</h2>
        <p className="muted">{user.email}</p>
        <form className="form-stack" onSubmit={event => {
          event.preventDefault();
          const body = fields(event.currentTarget);
          action(async () => { const { data } = await api.put('/account', body); setUser(data); flash('Profile updated.'); });
        }}><label>Full name<input name="name" defaultValue={user.name} required maxLength="120" /></label>
          <button className="button primary" disabled={busy}>Save profile</button></form>
        <div className="account-links"><Link to="/orders">Order history</Link>{user.roles.includes('ADMIN') && <Link to="/admin">Store administration</Link>}</div>
      </section>
      <section className="surface"><h2>Change password</h2>
        <form className="form-stack" onSubmit={event => {
          event.preventDefault();
          const body = fields(event.currentTarget);
          action(async () => { await api.put('/account/password', body); clear(); flash('Password changed. Sign in again.'); navigate('/login'); });
        }}>
          <label>Current password<input type="password" name="current" required autoComplete="current-password" /></label>
          <label>New password<input type="password" name="password" minLength="10" maxLength="72" required autoComplete="new-password" /></label>
          <button className="button outline" disabled={busy}>Change password</button>
        </form>
      </section>
      <section className="surface address-section"><div className="section-heading"><h2>Delivery addresses</h2>
        <button className="button outline" onClick={() => setEditing({})}>Add address</button></div>
        <Failure error={addresses.error} />{addresses.pending && <p role="status">Loading addresses…</p>}
        {addresses.data?.length === 0 && <p className="muted">You haven’t saved an address.</p>}
        {editing && <AddressForm key={editing.id || 'new'} value={editing} onCancel={() => setEditing(null)}
          onSaved={() => { setEditing(null); addresses.reload(); flash('Address saved.'); }} />}
        <div className="address-grid">{addresses.data?.map(address => <article key={address.id}><AddressText address={address} />
          <div className="action-row"><button className="plain text-link" onClick={() => setEditing(address)}>Edit</button>
            <button className="plain text-link" disabled={busy} onClick={() => action(async () => {
              await api.delete('/addresses/' + address.id); addresses.reload(); flash('Address removed.');
            })}>Remove</button></div></article>)}</div>
      </section>
    </div>
  </div>;
}


