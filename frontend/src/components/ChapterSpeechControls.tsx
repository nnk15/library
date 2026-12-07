'use client';

import { Pause, Play, Square, Volume2 } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { speechChunks } from '@/lib/reading-prefs';
import styles from './ChapterReaderClient.module.css';

let continueAt: string | null = null;

interface Props {
  chapterId: string;
  currentHref: string;
  nextHref: string | null;
  content: string;
  language?: string;
  rate: number;
  autoNext: boolean;
  ready: boolean;
  onRateChange: (rate: number) => void;
  onAutoNextChange: (autoNext: boolean) => void;
  onNext: (href: string) => void;
}

export function ChapterSpeechControls(props: Props) {
  const current = useRef(props);
  current.current = props;
  const speech = useRef({ run: 0, utterance: null as SpeechSynthesisUtterance | null });
  const autoplayChecked = useRef(false);
  const [supported, setSupported] = useState(false);
  const [mode, setMode] = useState<'idle' | 'speaking' | 'paused'>('idle');
  const [error, setError] = useState(false);

  function start() {
    const synth = window.speechSynthesis;
    const { content, language } = current.current;
    const chunks = speechChunks(content);
    const state = speech.current;
    const run = ++state.run;
    synth.cancel();
    synth.resume();
    setError(false);
    setMode('speaking');
    const locale = language === 'en' ? 'en-US' : 'vi-VN';

    function speak(index: number) {
      if (run !== state.run) return;
      if (index >= chunks.length) {
        state.utterance = null;
        setMode('idle');
        const { autoNext, nextHref, onNext } = current.current;
        if (autoNext && nextHref) {
          continueAt = nextHref;
          onNext(nextHref);
        }
        return;
      }
      const utterance = new SpeechSynthesisUtterance(chunks[index]);
      utterance.lang = locale;
      utterance.rate = current.current.rate;
      const voices = synth.getVoices();
      const voice = voices.find((item) => item.lang.toLowerCase() === locale.toLowerCase())
        ?? voices.find((item) => item.lang.toLowerCase().startsWith(locale.slice(0, 2)));
      if (voice) utterance.voice = voice;
      utterance.onend = () => speak(index + 1);
      utterance.onerror = () => {
        if (run !== state.run) return;
        state.utterance = null;
        setMode('idle');
        setError(true);
      };
      state.utterance = utterance;
      synth.speak(utterance);
    }

    speak(0);
  }

  useEffect(() => {
    const state = speech.current;
    const available = 'speechSynthesis' in window && 'SpeechSynthesisUtterance' in window;
    setSupported(available);
    return () => {
      state.run++;
      if (state.utterance && available) window.speechSynthesis.cancel();
      state.utterance = null;
    };
  }, [props.chapterId]);

  useEffect(() => {
    if (!supported || !props.ready || autoplayChecked.current) return;
    autoplayChecked.current = true;
    const pending = continueAt;
    continueAt = null;
    if (pending === props.currentHref) start();
  }, [props.currentHref, props.ready, supported]);

  function playPause() {
    if (mode === 'idle') start();
    if (mode === 'speaking') {
      window.speechSynthesis.pause();
      setMode('paused');
    }
    if (mode === 'paused') {
      window.speechSynthesis.resume();
      setMode('speaking');
    }
  }

  function stop() {
    speech.current.run++;
    speech.current.utterance = null;
    window.speechSynthesis.cancel();
    setMode('idle');
  }

  if (!supported) return null;
  return (
    <div className={styles.speech} aria-label="Nghe chương">
      <button type="button" className={styles.toolBtn} onClick={playPause}>
        {mode === 'idle' ? <Volume2 aria-hidden="true" size={16} /> : mode === 'speaking' ? <Pause aria-hidden="true" size={16} /> : <Play aria-hidden="true" size={16} />}
        {mode === 'idle' ? 'Nghe sách' : mode === 'speaking' ? 'Tạm dừng' : 'Nghe tiếp'}
      </button>
      {mode !== 'idle' && (
        <button type="button" className={styles.toolBtn} onClick={stop}>
          <Square aria-hidden="true" size={14} /> Dừng
        </button>
      )}
      <label className={styles.inlineField}>Tốc độ
        <select value={props.rate} onChange={(event) => props.onRateChange(Number(event.target.value))}>
          {[0.75, 1, 1.25, 1.5, 2].map((rate) => <option key={rate} value={rate}>{rate}×</option>)}
        </select>
      </label>
      <label className={styles.checkbox}><input type="checkbox" checked={props.autoNext} onChange={(event) => props.onAutoNextChange(event.target.checked)} /> Tự chuyển chương</label>
      {error && <span role="status" className={styles.speechError}>Không phát được giọng đọc trên thiết bị.</span>}
    </div>
  );
}
