import React, { useEffect, useState } from 'react';
import { ArrowRight, ArrowUpRight, ChevronLeft, ChevronRight, ShoppingBag, Star } from 'lucide-react';
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { Empty, Failure, Picture, ProductCard, RemoteShelf, Save, Skeleton } from '../components/Shop';
import { useStore } from '../context/Store';
import { useRemote } from '../hooks/useRemote';
import { categoryUrl, departments } from '../layouts/Storefront';
import { api, errorText, money } from '../services/api';

const image = name => '/editorial/' + name + '.jpg';
const departmentImages = [
  'weekend-shirt', 'everyday-oxford', 'play-day',
  'daily-ritual', 'sunday-ceramics'
];

export function Home() {
  const { user } = useStore();
  const options = useRemote('/catalog/options');
  const offers = useRemote('/catalog/offers');
  const offer = offers.data?.[0];
  return <>
    <section className="hero wrap">
      <div className="hero-copy">
        <p className="eyebrow"><span /> The new season edit</p>
        <h1>Good style.<br /><em>On repeat.</em></h1>
        <p>Easy layers, sharp silhouettes and everyday pieces you’ll keep reaching for.</p>
        <Link to="/shop" className="button primary">Explore the collection <ArrowRight size={18} /></Link>
      </div>
      <div className="hero-image">
        <Picture src={image('hero')} alt="Shoppers selecting clothes from a fashion rack" loading="eager" fetchPriority="high" />
        <Link to="/shop?sort=newest" className="hero-tag">Shop new arrivals <ArrowUpRight size={16} /></Link>
      </div>
    </section>
    <div className="wrap">
      <section className="categories">
        <div className="section-heading"><div><p className="eyebrow">Find your everyday</p><h2>Shop by department</h2></div>
          <Link to="/shop" className="text-link">Explore all <ArrowUpRight size={16} /></Link></div>
        <div className="category-grid">{departments.map((category, index) => <Link key={category} to={categoryUrl(category)}>
          <Picture src={image(departmentImages[index])} alt="" /><span>{category}<ArrowUpRight size={17} /></span></Link>)}</div>
      </section>
      <RemoteShelf path="/recommendations/trending" title="Trending now" eyebrow="The StyleSquare edit" to="/shop?sort=popularity" />
      {offer && <section className="offer">
        <div><p className="eyebrow">Current offer</p><h2>Meet your new favourites.</h2>
          <p>Take {offer.kind === 'PERCENT' ? Number(offer.amount) + '%' : money(offer.amount)} off
            eligible orders{offer.minimum > 0 && ' of ' + money(offer.minimum) + ' or more'}
            {offer.maximum && ', up to ' + money(offer.maximum)} with <strong>{offer.code}</strong>.</p></div>
        <Link to="/shop" className="button secondary">Shop the offer <ArrowRight size={17} /></Link>
      </section>}
      {user && <><RemoteShelf path="/recommendations/personalized" title="Recommended for you" />
        <RemoteShelf path="/recommendations/recently-viewed" title="Recently viewed" /></>}
      <RemoteShelf path="/products?sort=newest&limit=8" title="New arrivals" to="/shop?sort=newest" />
      <section className="brands"><h2>Shop by brand</h2><Failure error={options.error} /><div>
        {options.data?.brands?.map(brand => <Link key={brand.id} to={'/shop?' + new URLSearchParams({ brand: brand.name })}>{brand.name} <ArrowUpRight size={17} /></Link>)}</div></section>
      <RemoteShelf path="/products?sort=popularity&limit=4" title="Bestsellers" to="/shop?sort=popularity" />
    </div>
  </>;
}

export function Listing() {
  const [params, setParams] = useSearchParams();
  const options = useRemote('/catalog/options');
  const listing = useRemote('/products?' + params);
  const value = key => params.get(key) || '';
  const change = (key, next) => {
    const copy = new URLSearchParams(params);
    if (next === '') copy.delete(key); else copy.set(key, String(next));
    if (key !== 'page') copy.delete('page');
    setParams(copy);
  };
  const select = (name, label, items) => <label>{label}<select className="form-select" value={value(name)} onChange={event => change(name, event.target.value)}>
    <option value="">All {label.toLowerCase()}</option>{items.map(item => <option key={item}>{item}</option>)}</select></label>;
  return <div className="wrap page">
    <div className="crumb"><Link to="/">Home</Link> / Shop</div>
    <h1>{value('q') ? 'Results for “' + value('q') + '”' : value('category') || value('brand') || 'Shop the collection'}</h1>
    <div className="listing-layout">
      <aside className="filters surface">
        <div className="section-heading"><h2>Filters</h2><button className="plain text-link" onClick={() => setParams({})}>Clear</button></div>
        <Failure error={options.error} />
        {select('category', 'Departments', options.data?.categories.map(item => item.name) || departments)}
        {select('brand', 'Brands', options.data?.brands.map(item => item.name) || [])}
        {select('size', 'Sizes', options.data?.sizes || [])}
        {select('color', 'Colors', options.data?.colors || [])}
        <form key={value('min') + ':' + value('max')} onSubmit={event => {
          event.preventDefault();
          const values = new FormData(event.currentTarget);
          const next = new URLSearchParams(params);
          for (const key of ['min', 'max']) {
            if (values.get(key)) next.set(key, values.get(key)); else next.delete(key);
          }
          next.delete('page');
          setParams(next);
        }}><fieldset><legend>Price range</legend><div className="range">
          <input aria-label="Minimum price" type="number" name="min" min="0" placeholder="Min ₹" defaultValue={value('min')} />
          <input aria-label="Maximum price" type="number" name="max" min="0" placeholder="Max ₹" defaultValue={value('max')} />
        </div><button className="text-link plain">Apply price</button></fieldset></form>
        <label>Minimum rating<select className="form-select" value={value('rating')} onChange={event => change('rating', event.target.value)}>
          <option value="">Any rating</option>{[1, 2, 3, 4, 5].map(rating => <option value={rating} key={rating}>{rating} stars</option>)}</select></label>
      </aside>
      <section>
        <div className="list-controls"><span>{listing.data ? listing.data.total + ' products' : 'Products'}</span>
          <label>Sort by <select className="form-select" value={value('sort') || 'newest'} onChange={event => change('sort', event.target.value)}>
            <option value="newest">Newest</option><option value="popularity">Popularity</option>
            <option value="price-asc">Price low to high</option><option value="price-desc">Price high to low</option>
          </select></label></div>
        <Failure error={listing.error} />
        {listing.pending && <Skeleton count={6} />}
        {listing.data?.total === 0 && <Empty title="No styles matched"><button className="button outline" onClick={() => setParams({})}>Clear filters</button></Empty>}
        {!!listing.data?.items.length && <div className="product-grid">{listing.data.items.map(product => <ProductCard product={product} key={product.id} />)}</div>}
        {listing.data?.total > listing.data?.limit && <div className="pagination-controls">
          <button className="button outline" disabled={listing.data.page === 0} onClick={() => change('page', listing.data.page - 1)}><ChevronLeft size={17} /> Previous</button>
          <span>Page {listing.data.page + 1} of {Math.ceil(listing.data.total / listing.data.limit)}</span>
          <button className="button outline" disabled={(listing.data.page + 1) * listing.data.limit >= listing.data.total}
            onClick={() => change('page', listing.data.page + 1)}>Next <ChevronRight size={17} /></button>
        </div>}
      </section>
    </div>
  </div>;
}

export function ProductPage() {
  const { id } = useParams();
  return <ProductDetail key={id} id={id} />;
}

function ProductDetail({ id }) {
  const { user, setBag, changeBag, flash, refreshSaved } = useStore();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const location = useLocation();
  const detail = useRemote('/products/' + id);
  const [imageIndex, setImageIndex] = useState(0);
  const [color, setColor] = useState('');
  const [size, setSize] = useState('');
  const [busy, setBusy] = useState(false);
  const product = detail.data;
  const signingIn = () => navigate('/login', { state: { from: location.pathname + location.search } });

  useEffect(() => {
    if (user && product?.id) api.post('/products/' + id + '/view').catch(() => {});
  }, [id, user?.id, product?.id]);

  if (detail.pending) return <div className="wrap page"><Skeleton count={2} /></div>;
  if (!product) return <div className="wrap page"><Failure error={detail.error} /><Link to="/shop">Back to the collection</Link></div>;

  const colors = [...new Set(product.variants.map(item => item.color))];
  const selectedColor = color || (colors.length === 1 ? colors[0] : '');
  const sizes = [...new Set(product.variants.filter(item => !selectedColor || item.color === selectedColor).map(item => item.size))];
  const chosen = product.variants.find(item => item.color === selectedColor && item.size === size);
  const inWishlist = params.has('wishlist');

  async function add() {
    if (!user) return signingIn();
    setBusy(true);
    try {
      if (inWishlist) {
        const { data } = await api.post('/wishlist/' + id + '/cart', { variantId: chosen.id });
        setBag(data);
        await refreshSaved();
      } else await changeBag('post', '/items/' + chosen.id, { quantity: 1 });
      flash('Added to your bag.');
    } catch (error) { flash(errorText(error), true); }
    finally { setBusy(false); }
  }

  async function review(event) {
    event.preventDefault();
    if (!user) return signingIn();
    const fields = new FormData(event.currentTarget);
    try {
      await api.put('/products/' + id + '/review', { rating: Number(fields.get('rating')), body: fields.get('body') });
      detail.reload();
      flash('Review submitted.');
    } catch (error) { flash(errorText(error), true); }
  }

  return <div className="wrap page">
    <div className="crumb"><Link to="/">Home</Link> / <Link to={categoryUrl(product.category)}>{product.category}</Link> / {product.name}</div>
    <div className="detail-grid">
      <div><Picture src={product.images[imageIndex] || product.image} alt={product.name} className="detail-photo" loading="eager" />
        {product.images.length > 1 && <div className="thumbs">{product.images.map((src, index) =>
          <button className="plain" aria-label={'Product image ' + (index + 1)} aria-pressed={index === imageIndex} key={index} onClick={() => setImageIndex(index)}>
            <Picture src={src} alt="" /></button>)}</div>}</div>
      <div className="detail-info">
        <p className="eyebrow">{product.brand}</p><h1>{product.name}</h1>
        <p className="rating"><Star size={16} /> {product.review_count ? Number(product.rating).toFixed(1) + ' · ' + product.review_count + ' ratings' : 'No ratings yet'}</p>
        <p className="detail-price">{money(product.price)} <del>{money(product.original_price)}</del>
          {product.discount > 0 && <span> {product.discount}% off</span>}</p>
        <p>{product.description}</p>
        <fieldset className="variant-choice"><legend>Colour</legend>{colors.map(option => <button type="button" className="chip" key={option}
          aria-pressed={selectedColor === option} onClick={() => { setColor(option); setSize(''); }}>{option}</button>)}</fieldset>
        <fieldset className="variant-choice"><legend>Size</legend>{sizes.map(option => <button type="button" className="chip" key={option}
          disabled={!product.variants.some(item => item.size === option && (!selectedColor || item.color === selectedColor) && item.stock > 0)}
          aria-pressed={size === option} onClick={() => setSize(option)}>{option}</button>)}</fieldset>
        <p className="muted">{chosen ? (chosen.stock ? 'In stock · SKU ' + chosen.sku : 'Out of stock') :
          (product.variants.some(item => item.stock > 0) ? 'Select a size and colour.' : 'Currently out of stock.')}</p>
        <div className="action-row"><button className="button primary" disabled={!chosen?.stock || busy} onClick={add}>
          <ShoppingBag size={18} /> {inWishlist ? 'Move to bag' : 'Add to bag'}</button><Save product={product} labelled /></div>
        <div className="spec"><h2>Product details</h2><p>{product.specifications}</p></div>
      </div>
    </div>
    <RemoteShelf title="Similar products" path={'/recommendations/similar/' + id} />
    <RemoteShelf title="Frequently bought together" path={'/recommendations/frequently-bought-together/' + id} />
    {user && <RemoteShelf title="You may also like" path="/recommendations/personalized" />}
    <section className="reviews shelf"><h2>Customer reviews</h2>
      {!product.reviews.length && <p className="muted">No customer reviews yet.</p>}
      {product.reviews.map((item, index) => <article key={index}><b>{item.name}</b><p>{item.rating}/5 · {item.body}</p></article>)}
      {user && <form className="form-stack surface review-form" onSubmit={review}>
        <h3>Review a delivered item</h3><label>Rating<select name="rating" className="form-select">{[5, 4, 3, 2, 1].map(number => <option key={number}>{number}</option>)}</select></label>
        <label>Your review<textarea name="body" required maxLength="1200" /></label><button className="button outline">Submit review</button>
      </form>}
    </section>
  </div>;
}



