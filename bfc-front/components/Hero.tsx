import React, { useState, useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';
import './Hero.css';
import contact from '../src/assets/contact2.png';
import reandaLogo from '../src/assets/reanda.png';
import { API_URL } from '../utils/constants';
import { useT, useLanguage, localizedField } from '../src/i18n';

type RepLink = {
  label: string;
  labelFr?: string;
  labelAr?: string;
  to: string;
  flag: string;
};

const HERO_VIDEO_SRC = '/videos/reanda_accord.mp4';

export const Hero: React.FC = () => {
  const t = useT();
  const { lang } = useLanguage();

  // Static fallback until the API responds. Country names are proper nouns,
  // so they are shown as-is through localizedField() (which renders the
  // per-language labelFr/labelAr variants when the content author provided
  // them for API-provided representatives).
  const fallbackRepresentativeLinks: RepLink[] = [
    { label: 'Congo', to: '/representatives/congo', flag: 'https://flagcdn.com/w320/cg.png' },
    { label: 'Senegal', to: '/representatives/senegal', flag: 'https://flagcdn.com/w320/sn.png' },
    { label: 'Tunisia', to: '/representatives/tunisia', flag: 'https://flagcdn.com/w320/tn.png' },
    { label: 'Guinea', to: '/representatives/guinea', flag: 'https://flagcdn.com/w320/gn.png' },
    { label: 'Mauritania', to: '/representatives/mauritania', flag: 'https://flagcdn.com/w320/mr.png' },
  ];

  const [repLinks, setRepLinks] = useState<RepLink[]>(fallbackRepresentativeLinks);
  const [localRep, setLocalRep] = useState<any>(null);
  const localizedRepLinks: RepLink[] = repLinks.map((rep) => ({
    ...rep,
    label: localizedField(rep, 'label', lang),
  }));
  const containerRef = useRef<HTMLDivElement | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const contentRef = useRef<HTMLDivElement | null>(null);
  const videoPanelRef = useRef<HTMLDivElement | null>(null);
  const videoCaptionRef = useRef<HTMLDivElement | null>(null);

  // Fetch representatives dynamically from backend  useEffect(() => {
    fetch(`${API_URL}/api/representatives`)
      .then((res) => res.json())
      .then((data) => {
        if (Array.isArray(data) && data.length > 0) {
          const formatted: RepLink[] = data.map((rep: any) => ({
            label: rep.slug || rep.title || rep.location,
            labelFr: rep.titleFr,
            labelAr: rep.titleAr,
            to: `/representatives/${rep.slug}`,
            flag: rep.flagIconUrl?.startsWith('http')
              ? rep.flagIconUrl
              : `${API_URL}${rep.flagIconUrl?.startsWith('/') ? '' : '/'}${rep.flagIconUrl || ''}`,
          }));
          setRepLinks(formatted);
        }
      })
      .catch((err) => console.error('Error fetching representatives for hero:', err));
  }, []);

  // Detect viewer's country using IP geolocation and show their local representative  useEffect(() => {
        const fetchLocalRep = async () => {
      try {
        // Ask the backend to detect the viewer's country from their IP
        // and return the matching local representative (avoids CORS issues).
        const res = await fetch(`${API_URL}/api/representatives/local`, { cache: 'no-store' });
        if (res.ok) {
          const rep = await res.json();
          setLocalRep(rep);
        }
      } catch (err) {
        console.error('Error fetching local representative:', err);
      }
    };    fetchLocalRep();  }, []);

  // Scroll animation: video panel floats up, hero content is pushed up.
  // Target progress comes from scroll; rendered progress eases toward it every
  // frame (lerp) so the panel glides instead of snapping — the "floating" feel.
  // The video plays on its own continuously; scroll only moves the panel.
  useEffect(() => {
    let rafId: number;
    let target = 0;
    let current = 0;
    let lastTime = performance.now();

    const readScroll = () => {
      if (!containerRef.current) return;
      const rect = containerRef.current.getBoundingClientRect();
      const totalScroll = containerRef.current.clientHeight - window.innerHeight;
      if (totalScroll <= 0) return;
      const scrolled = Math.max(0, -rect.top);
      // One-scroll takeover: 200vh wrapper → one viewport of scrolling = full progress
      target = Math.min(1, scrolled / totalScroll);
    };

    const tick = (now: number) => {
      // Time-based lerp (~0.085 per 16ms) — frame-rate independent easing
      const dt = Math.min(64, now - lastTime) / 16.67;
      lastTime = now;
      current += (target - current) * (1 - Math.pow(1 - 0.085, dt));
      if (Math.abs(target - current) < 0.0004) current = target;

      const p = current;

      // 1. Video panel: starts at bottom, floats up to cover the hero
      if (videoPanelRef.current) {
        videoPanelRef.current.style.transform = `translateY(${(1 - p) * 100}%)`;
      }

      // 2. Hero content: pushed upward and fades out as video rises beneath it
      if (contentRef.current) {
        contentRef.current.style.transform = `translateY(-${p * 40}%)`;
        contentRef.current.style.opacity = `${Math.max(0, 1 - p * 1.5)}`;
      }

      // 3. Caption fades in once the panel has mostly taken over
      if (videoCaptionRef.current) {
        const captionIn = Math.min(1, Math.max(0, (p - 0.55) / 0.35));
        videoCaptionRef.current.style.opacity = `${captionIn}`;
        videoCaptionRef.current.style.transform = `translateY(${(1 - captionIn) * 28}px)`;
      }

      rafId = requestAnimationFrame(tick);
    };

    window.addEventListener('scroll', readScroll, { passive: true });
    window.addEventListener('resize', readScroll, { passive: true });
    readScroll();
    rafId = requestAnimationFrame(tick);

    return () => {
      window.removeEventListener('scroll', readScroll);
      window.removeEventListener('resize', readScroll);
      cancelAnimationFrame(rafId);
    };
  }, []);

  return (
    <div ref={containerRef} className="hero-scroll-wrapper">
      <section id="home" className="hero">

        {/* Background image layer */}
        <div className="hero__bg">
          <img
            src="https://images.unsplash.com/photo-1497366216548-37526070297c?q=65&w=1400&auto=format&fit=crop"
            alt={t('hero.bgImageAlt')}
            className="hero__bg-image"
            width={1400}
            height={933}
            loading="eager"
            fetchPriority="high"
            decoding="async"
          />
          <div className="hero__bg-overlay"></div>
        </div>

        {/* Hero content — pushed upward by the rising video panel */}
        <div ref={contentRef} className="hero__content">
          <div className="hero__intro">
            <span className="hero__eyebrow">{t('hero.eyebrow')}</span>
            <div className="hero__headline">
              <h1 className="hero__title">
                {t('hero.titleBrand')}<br />
                {t('hero.titleWord1')} <span className="hero__title-accent">{t('hero.titleAmp')}</span><br />
                {t('hero.titleWord2')}
              </h1>
              <nav className="hero__representatives" aria-label={t('hero.representativesAria')}>
                <p className="hero__representatives-label">{t('hero.groupLabel')}</p>
                <ul className="hero__representative-list">
                  {localizedRepLinks.map((country) => (
                    <li key={country.to}>
                      <Link
                        to={country.to}
                        className="hero__representative-link"
                        aria-label={country.label}
                        title={country.label}
                      >
                        <img
                          src={country.flag}
                          alt=""
                          className="hero__representative-flag"
                          width={18}
                          height={12}
                          loading="lazy"
                          decoding="async"
                        />
                        <span className="hero__representative-name">{country.label}</span>
                      </Link>
                    </li>
                  ))}
                </ul>
              </nav>
              <div className="hero__local-rep-slot" style={{ minHeight: '4.5rem' }}>
                {localRep && (
                  <div className="hero__local-rep" style={{ marginTop: '1rem', padding: '0.75rem 1rem', background: 'rgba(255,255,255,0.15)', borderRadius: '0.5rem', backdropFilter: 'blur(4px)' }}>
                    <p style={{ margin: 0, fontSize: '0.85rem', opacity: 0.9 }}>Your local representative:</p>
                    <Link to={`/representatives/${localRep.slug}`} style={{ color: '#fff', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '0.5rem', textDecoration: 'none' }}>
                      <img src={localRep.flagIconUrl?.startsWith('http') ? localRep.flagIconUrl : `${API_URL}${localRep.flagIconUrl?.startsWith('/') ? '' : '/'}${localRep.flagIconUrl || ''}`} alt="" width={24} height={16} style={{ width: '24px', height: '16px', objectFit: 'cover', borderRadius: '2px' }} />
                      <span>{localRep.title || localRep.location}</span>
                    </Link>
                  </div>
                )}
              </div>
            </div>
          </div>

          {/* Floating consultation card */}
          <div className="hero__card">
            <div className="hero__card-image">
              <img src={contact} alt={t('hero.cardImageAlt')} className="hero__card-image-img" width={400} height={300} />
              <div className="hero__card-image-overlay"></div>
            </div>
            <a
              href="https://wa.me/21658422199"
              target="_blank"
              rel="noopener noreferrer"
              className="hero__card-footer"
            >
              <div>
                <p className="hero__card-meta">{t('hero.talkToExpert')}</p>
                <p className="hero__card-title">{t('hero.bookConsultation')}</p>
              </div>
              <span className="hero__card-link" aria-hidden="true">
                <ArrowRight size={20} />
              </span>
            </a>
          </div>
        </div>

        {/* Video panel — slides up from bottom covering the entire hero */}
        <div ref={videoPanelRef} className="hero__video-panel">
          {/* Shadow bar cast at the top leading edge of the rising panel */}
          <div className="hero__video-panel-shadow" />
          <video
            ref={videoRef}
            src={HERO_VIDEO_SRC}
            className="hero__video-panel-video"
            muted
            autoPlay
            loop
            playsInline
            preload="auto"
          />
          {/* Minimal black veil so the type stays legible without flattening the footage */}
          <div className="hero__video-overlay" aria-hidden="true" />
          {/* Modern caption that fades in as the panel takes over */}
          <div ref={videoCaptionRef} className="hero__video-caption">
            <span className="hero__video-eyebrow">{t('hero.videoEyebrow')}</span>
            <h2 className="hero__video-title">
              {t('hero.videoTitle1')}<br />
              <span className="hero__video-title-accent">{t('hero.videoTitle2')}</span>
            </h2>
            <p className="hero__video-sub">
              {t('hero.videoSub')}
            </p>
            {/* Mobile-only Reanda network stats — same figures as the
                About page "Reanda International" block */}
            <div className="hero__video-stats">
              <img className="hero__video-stats-logo" src={reandaLogo} alt="" aria-hidden="true" />
              <div className="hero__video-stat">
                <span className="hero__video-stat-num">{t('hero.statRank')}</span>
                <span className="hero__video-stat-label">{t('hero.statNetwork')}</span>
              </div>
              <div className="hero__video-stat">
                <span className="hero__video-stat-num">{t('hero.statCountriesValue')}</span>
                <span className="hero__video-stat-label">{t('hero.statCountries')}</span>
              </div>
              <div className="hero__video-stat">
                <span className="hero__video-stat-num">{t('hero.statOfficesValue')}</span>
                <span className="hero__video-stat-label">{t('hero.statOffices')}</span>
              </div>
              <div className="hero__video-stat">
                <span className="hero__video-stat-num">{t('hero.statStaffValue')}</span>
                <span className="hero__video-stat-label">{t('hero.statStaff')}</span>
              </div>
            </div>
          </div>
        </div>

      </section>
    </div>
  );
};
