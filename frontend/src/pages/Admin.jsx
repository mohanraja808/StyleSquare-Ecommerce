import React, { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Failure } from '../components/Shop';
import { useStore } from '../context/Store';
import { useRemote } from '../hooks/useRemote';
import { api, date, errorText, money, statusText } from '../services/api';
import { fields } from './Account';

const tabs = ['Dashboard', 'Products', 'Orders', 'Customers', 'Coupons', 'Categories', 'Brands', 'Reviews'];
const statuses = ['PLACED', 'CONFIRMED', 'PACKED', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED'];
const moneyMetrics = new Set(['revenue']);

function Table({ headings, children }) {
  return <div className="table-scroll"><table className="table align-middle">
    <thead><tr>{headings.map(item => <th scope="col" key={item}>{item}</th>)}</tr></thead><tbody>{children}</tbody>
  </table></div>;
}

function useAdminAction(reload) {
  const { flash } = useStore();
  const [busy, setBusy] = useState(false);
  async function run(request, message = 'Changes saved.', refresh = true) {
    setBusy(true);
    try {
      await request();
      if (refresh) reload?.();
      flash(message);
    } catch (error) { flash(errorText(error), true); }
    finally { setBusy(false); }
  }
  return { run, busy };
}

function Dashboard() {
  const { data, error, pending } = useRemote('/admin/dashboard');
  if (!data) return <><Failure error={error} />{pending && <p role="status">Loading dashboard…</p>}</>;
  const peak = Math.max(1, ...data.monthlySales.map(item => Number(item.revenue)));
  return <>
    <div className="metrics">{Object.entries(data.totals).map(([name, value]) => <div className="surface" key={name}>
      <p>{statusText(name)}</p><strong>{moneyMetrics.has(name) ? money(value) : value}</strong></div>)}</div>
    <div className="admin-panels"><section className="surface"><h2>Monthly sales</h2>
      {!data.monthlySales.length && <p>No recorded revenue yet.</p>}
      {data.monthlySales.map(item => <div className="chart-row" key={item.month}><span>{item.month}</span>
        <div className="chart-track"><div style={{ width: (100 * item.revenue / peak) + '%' }} /></div><b>{money(item.revenue)}</b></div>)}</section>
      <section className="surface"><h2>Low stock</h2><Table headings={['Product', 'SKU', 'Stock']}>{data.lowStock.map(item =>
        <tr key={item.sku}><td>{item.name}</td><td>{item.sku}</td><td>{item.stock}</td></tr>)}</Table>
        {!data.lowStock.length && <p>No low-stock variants.</p>}</section>
      <section className="surface"><h2>Recent orders</h2><Table headings={['Order', 'Status', 'Total']}>{data.recentOrders.map(item =>
        <tr key={item.id}><td>{item.number}</td><td>{statusText(item.status)}</td><td>{money(item.total)}</td></tr>)}</Table>
        {!data.recentOrders.length && <p>No orders yet.</p>}</section>
      <section className="surface"><h2>Top-selling products</h2><Table headings={['Product', 'Units']}>{data.topProducts.map(item =>
        <tr key={item.name}><td>{item.name}</td><td>{item.units}</td></tr>)}</Table>{!data.topProducts.length && <p>No sales yet.</p>}</section>
    </div>
  </>;
}

function Pager({ page, onPage, size }) {
  return <div className="pagination-controls"><button className="button outline" disabled={page === 0} onClick={() => onPage(page - 1)}>Previous</button>
    <span>Page {page + 1}</span><button className="button outline" disabled={size < 50} onClick={() => onPage(page + 1)}>Next</button></div>;
}

function Products() {
  const [page, setPage] = useState(0);
  const [product, setProduct] = useState(null);
  const list = useRemote('/admin/products?page=' + page);
  const detail = useRemote(product && product !== 'new' ? '/admin/products/' + product : null);
  const options = useRemote('/catalog/options');
  const { run, busy } = useAdminAction(() => { list.reload(); detail.reload(); });
  if (product) return <section className="surface"><div className="section-heading"><h2>{product === 'new' ? 'Add product' : 'Edit product'}</h2>
    <button className="button outline" onClick={() => setProduct(null)}>Back to products</button></div>
    <Failure error={detail.error || options.error} />
    {options.data && (product === 'new' || detail.data) && <ProductEditor key={product} product={detail.data} options={options.data}
      busy={busy} run={run} onCreate={setProduct} />}
    {detail.data && <Variants product={detail.data} busy={busy} run={run} />}
  </section>;
  return <section className="surface"><div className="section-heading"><h2>Catalog products</h2>
    <button className="button primary" onClick={() => setProduct('new')}>Add product</button></div><Failure error={list.error} />
    <Table headings={['Name', 'Brand', 'Department', 'Price', 'Active', 'Actions']}>{list.data?.map(item =>
      <tr key={item.id}><td>{item.name}</td><td>{item.brand}</td><td>{item.category}</td><td>{money(item.price)}</td><td>{item.active ? 'Yes' : 'No'}</td>
        <td><div className="action-row"><button className="plain text-link" onClick={() => setProduct(item.id)}>Edit</button>
          {item.active && <button className="plain text-link" disabled={busy} onClick={() => run(() => api.delete('/admin/products/' + item.id), 'Product archived.')}>Archive</button>}</div></td></tr>)}</Table>
    {list.data && <Pager page={page} onPage={setPage} size={list.data.length} />}
  </section>;
}

function ProductEditor({ product, options, busy, run, onCreate }) {
  const [images, setImages] = useState(product?.images?.join('\n') || '');
  function submit(event) {
    event.preventDefault();
    const body = fields(event.currentTarget);
    body.images = images.split('\n').map(item => item.trim()).filter(Boolean);
    body.active = body.active === 'on';
    for (const key of ['brandId', 'categoryId', 'originalPrice', 'price']) body[key] = Number(body[key]);
    run(async () => {
      if (product) await api.put('/admin/products/' + product.id, body);
      else { const { data } = await api.post('/admin/products', body); onCreate(data.id); }
    });
  }
  const term = (items, name, label, value) => <label>{label}<select name={name} className="form-select" required defaultValue={value || ''}>
    <option value="">Select {label.toLowerCase()}</option>{items.map(item => <option value={item.id} key={item.id}>{item.name}</option>)}</select></label>;
  return <form className="form-stack" onSubmit={submit}>
    <div className="form-grid">
      <label>Product name<input name="name" defaultValue={product?.name} required maxLength="160" /></label>
      <label>Product type<input name="productType" defaultValue={product?.product_type} required maxLength="80" /></label>
      {term(options.brands, 'brandId', 'Brand', product?.brand_id)}
      {term(options.categories, 'categoryId', 'Department', product?.category_id)}
      <label>List price<input name="originalPrice" defaultValue={product?.original_price} type="number" step=".01" min=".01" required /></label>
      <label>Selling price<input name="price" defaultValue={product?.price} type="number" step=".01" min=".01" required /></label>
    </div>
    <label>Description<textarea name="description" maxLength="15000" defaultValue={product?.description} required /></label>
    <label>Specifications<textarea name="specifications" maxLength="1000" defaultValue={product?.specifications} required /></label>
    <label>Image URLs, one per line<textarea value={images} onChange={event => setImages(event.target.value)} /></label>
    <label>Upload PNG or JPEG images<input type="file" multiple accept="image/png,image/jpeg" disabled={busy} onChange={event => {
      const files = [...event.target.files];
      event.target.value = '';
      run(async () => {
        for (const file of files) {
          const form = new FormData();
          form.append('file', file);
          const { data } = await api.post('/admin/media', form);
          setImages(previous => [previous, data.url].filter(Boolean).join('\n'));
        }
      }, 'Images uploaded. Save the product to attach them.', false);
    }} /></label>
    <label className="check"><input type="checkbox" name="active" defaultChecked={product?.active ?? true} /> Available on the storefront</label>
    <button className="button primary" disabled={busy}>Save product</button>
  </form>;
}

function Variants({ product, busy, run }) {
  return <section className="admin-subsection"><h2>Variants and stock</h2>
    <Table headings={['SKU', 'Size', 'Colour', 'Stock', 'Availability']}>{product.variants.map(item =>
      <tr key={item.id}><td>{item.sku}</td><td>{item.size}</td><td>{item.color}</td>
        <td><form className="inline-form" onSubmit={event => {
          event.preventDefault();
          const stock = Number(fields(event.currentTarget).stock);
          run(() => api.put('/admin/variants/' + item.id + '/stock', { stock }));
        }}><input aria-label={'Stock for ' + item.sku} name="stock" type="number" min="0" max="1000000" defaultValue={item.stock} required />
          <button className="plain text-link" disabled={busy}>Update</button></form></td>
        <td><button className="plain text-link" disabled={busy}
          onClick={() => run(() => api.patch('/admin/variants/' + item.id, { enabled: !item.active }))}>{item.active ? 'Deactivate' : 'Activate'}</button></td></tr>)}</Table>
    <form className="form-stack" onSubmit={event => {
      event.preventDefault();
      const form = event.currentTarget;
      const body = fields(form);
      body.stock = Number(body.stock);
      run(async () => { await api.post('/admin/products/' + product.id + '/variants', body); form.reset(); });
    }}>
      <div className="form-grid">{['sku', 'size', 'color', 'stock'].map(name => <label key={name}>{name === 'sku' ? 'SKU' : statusText(name)}
        <input name={name} required type={name === 'stock' ? 'number' : 'text'} min={name === 'stock' ? '0' : undefined} /></label>)}</div>
      <button className="button outline" disabled={busy}>Add variant</button>
    </form>
  </section>;
}

function Taxonomy({ type }) {
  const { data, reload, error } = useRemote('/catalog/options');
  const { run, busy } = useAdminAction(reload);
  return <section className="surface"><h2>{statusText(type)}</h2><Failure error={error} />
    <form className="inline-form" onSubmit={event => {
      event.preventDefault();
      const form = event.currentTarget;
      const body = fields(form);
      run(async () => { await api.post('/admin/' + type, body); form.reset(); });
    }}><input aria-label="New name" name="name" placeholder="New name" maxLength="80" required /><button className="button primary" disabled={busy}>Add</button></form>
    <Table headings={['Name', 'Action']}>{data?.[type].map(item => <tr key={item.id}><td>
      <form className="inline-form" onSubmit={event => {
        event.preventDefault();
        const body = fields(event.currentTarget);
        run(() => api.put('/admin/' + type + '/' + item.id, body));
      }}><input aria-label={'Name for ' + item.name} name="name" defaultValue={item.name} required maxLength="80" />
        <button className="plain text-link" disabled={busy}>Rename</button></form></td>
      <td><button className="plain text-link" disabled={busy} onClick={() => run(() => api.delete('/admin/' + type + '/' + item.id), 'Removed.')}>Delete</button></td></tr>)}</Table>
  </section>;
}

function Coupons() {
  const [page, setPage] = useState(0);
  const list = useRemote('/admin/coupons?page=' + page);
  const { run, busy } = useAdminAction(list.reload);
  const [selected, select] = useState(null);
  function submit(event) {
    event.preventDefault();
    const body = fields(event.currentTarget);
    const url = '/admin/coupons/' + encodeURIComponent(body.code.trim());
    body.expiresAt = new Date(body.expiresAt).toISOString();
    body.active = body.active === 'on';
    body.advertised = body.advertised === 'on';
    body.maximum = body.maximum ? Number(body.maximum) : null;
    for (const key of ['amount', 'minimum', 'usageLimit']) body[key] = Number(body[key]);
    delete body.code;
    run(async () => { await api.put(url, body); select(null); });
  }
  const local = selected?.expires_at ? new Date(new Date(selected.expires_at).getTime() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16) : '';
  return <section className="surface"><div className="section-heading"><h2>Coupons</h2><button className="button primary" onClick={() => select({})}>Add coupon</button></div>
    <Failure error={list.error} />{selected && <form key={selected.code || 'new'} className="form-stack" onSubmit={submit}>
      <div className="form-grid"><label>Code<input name="code" defaultValue={selected.code} readOnly={!!selected.code} required minLength="2" maxLength="40" /></label>
        <label>Type<select className="form-select" name="kind" defaultValue={selected.kind}><option value="PERCENT">Percentage</option><option value="FIXED">Fixed amount</option></select></label>
        <label>Discount value<input name="amount" type="number" min=".01" step=".01" defaultValue={selected.amount} required /></label>
        <label>Minimum subtotal<input name="minimum" type="number" min="0" step=".01" defaultValue={selected.minimum ?? 0} required /></label>
        <label>Maximum discount<input name="maximum" type="number" min=".01" step=".01" defaultValue={selected.maximum} /></label>
        <label>Usage limit<input name="usageLimit" type="number" min="1" defaultValue={selected.usage_limit} required /></label>
        <label>Expires at<input name="expiresAt" type="datetime-local" defaultValue={local} required /></label>
      </div><label className="check"><input type="checkbox" name="active" defaultChecked={selected.active ?? true} /> Active</label><label className="check"><input type="checkbox" name="advertised" defaultChecked={selected.advertised ?? false} /> Show on the storefront</label>
      <div className="action-row"><button className="button primary" disabled={busy}>Save coupon</button>
        <button className="button outline" type="button" onClick={() => select(null)}>Close</button></div>
    </form>}
    <Table headings={['Code', 'Discount', 'Expires', 'Uses', 'Actions']}>{list.data?.map(item =>
      <tr key={item.code}><td>{item.code}</td><td>{item.kind === 'PERCENT' ? item.amount + '%' : money(item.amount)}</td>
        <td>{date(item.expires_at)}</td><td>{item.used} / {item.usage_limit}</td><td><div className="action-row">
          <button className="plain text-link" onClick={() => select(item)}>Edit</button>
          {item.active && <button className="plain text-link" disabled={busy} onClick={() => run(() => api.delete('/admin/coupons/' + item.code))}>Deactivate</button>}</div></td></tr>)}</Table>
    {list.data && <Pager page={page} onPage={setPage} size={list.data.length} />}
  </section>;
}

function Records({ tab }) {
  const [page, setPage] = useState(0);
  const [activeOrder, setActiveOrder] = useState(null);
  const order = useRemote(activeOrder ? '/admin/orders/' + activeOrder : null);
  const path = '/admin/' + tab;
  const list = useRemote(path + '?page=' + page);
  const { run, busy } = useAdminAction(() => { list.reload(); order.reload(); });
  const headings = {
    customers: ['Name', 'Email', 'Status', 'Action'], orders: ['Order', 'Total', 'Payment', 'Status', 'Actions'],
    reviews: ['Product', 'Customer', 'Rating', 'Review', 'Action']
  }[tab];
  function render(item) {
    if (tab === 'customers') return <tr key={item.id}><td>{item.name}</td><td>{item.email}</td><td>{item.enabled ? 'Active' : 'Disabled'}</td>
      <td><button className="plain text-link" disabled={busy} onClick={() => run(() => api.patch(path + '/' + item.id, { enabled: !item.enabled }))}>{item.enabled ? 'Disable' : 'Enable'}</button></td></tr>;
    if (tab === 'reviews') return <tr key={item.product_id + ':' + item.user_id}><td>{item.product}</td><td>{item.customer}</td><td>{item.rating}/5</td><td>{item.body}</td>
      <td><button className="plain text-link" disabled={busy} onClick={() => run(() => api.patch(path + '/' + item.product_id + '/' + item.user_id, { enabled: !item.visible }))}>{item.visible ? 'Hide' : 'Publish'}</button></td></tr>;
    const stage = statuses.indexOf(item.status);
    const next = stage >= 0 && statuses[stage + 1];
    return <tr key={item.id}><td><button className="plain text-link" onClick={() => setActiveOrder(item.id)}>{item.number}</button></td><td>{money(item.total)}</td>
      <td>{statusText(item.payment_status)}</td><td>{statusText(item.status)}</td><td><div className="action-row">
        {next && <button className="plain text-link" disabled={busy} onClick={() => run(() => api.patch(path + '/' + item.id, { status: next }))}>{statusText(next)}</button>}
        {['AWAITING_PAYMENT', 'PLACED', 'CONFIRMED', 'PACKED'].includes(item.status) &&
          <button className="plain text-link" disabled={busy} onClick={() => run(() => api.patch(path + '/' + item.id, { status: 'CANCELLED' }))}>Cancel</button>}</div></td></tr>;
  }
  return <section className="surface"><h2>{statusText(tab)}</h2><Failure error={list.error || order.error} />
    {order.data && <div className="admin-order-detail"><div className="section-heading"><h3>{order.data.number}</h3>
      <button className="plain text-link" onClick={() => setActiveOrder(null)}>Close</button></div><p>{order.data.address_snapshot}</p>
      {order.data.items.map(item => <p key={item.sku}>{item.quantity} × {item.name} ({item.size}, {item.color})</p>)}
      <p>{order.data.timeline.map(item => statusText(item.status)).join(' → ')}</p></div>}
    <Table headings={headings}>{list.data?.map(render)}</Table>{list.data && <Pager page={page} onPage={setPage} size={list.data.length} />}
  </section>;
}

export function Admin() {
  const [params, setParams] = useSearchParams();
  const tab = params.get('tab') || 'dashboard';
  return <div className="wrap page admin"><div className="section-heading"><div><p className="eyebrow">StyleSquare</p><h1>Store administration</h1></div>
    <Link to="/" className="button outline">View storefront</Link></div>
    <nav className="admin-nav" aria-label="Administration">{tabs.map(label => <button key={label} className="chip"
      aria-pressed={label.toLowerCase() === tab} onClick={() => setParams({ tab: label.toLowerCase() })}>{label}</button>)}</nav>
    {tab === 'dashboard' && <Dashboard />}
    {tab === 'products' && <Products />}
    {tab === 'coupons' && <Coupons />}
    {['categories', 'brands'].includes(tab) && <Taxonomy key={tab} type={tab} />}
    {['customers', 'orders', 'reviews'].includes(tab) && <Records key={tab} tab={tab} />}
  </div>;
}



