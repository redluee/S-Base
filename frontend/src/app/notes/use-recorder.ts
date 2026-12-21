"use client";

import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import { pickRecordingType, recordingFileName } from "./attachment-helpers";

export type RecorderError = "denied" | "failed";

const subscribeNever = () => () => {};
const recorderSupported = () => typeof MediaRecorder !== "undefined" && !!navigator.mediaDevices?.getUserMedia;

export function useRecorder() {
  const supported = useSyncExternalStore(subscribeNever, recorderSupported, () => false);
  const [recording, setRecording] = useState(false);
  const [elapsed, setElapsed] = useState(0);
  const recorder = useRef<MediaRecorder | null>(null);
  const stream = useRef<MediaStream | null>(null);
  const chunks = useRef<Blob[]>([]);
  const timer = useRef<ReturnType<typeof setInterval> | null>(null);
  const finish = useRef<((file: File | null) => void) | null>(null);

  const release = useCallback(() => {
    if (timer.current) clearInterval(timer.current);
    timer.current = null;
    stream.current?.getTracks().forEach((track) => track.stop());
    stream.current = null;
    recorder.current = null;
    setRecording(false);
  }, []);

  useEffect(
    () => () => {
      finish.current = null;
      if (recorder.current && recorder.current.state !== "inactive") recorder.current.stop();
      release();
    },
    [release],
  );

  const start = useCallback(async (): Promise<RecorderError | null> => {
    let media: MediaStream;
    try {
      media = await navigator.mediaDevices.getUserMedia({ audio: true });
    } catch {
      return "denied";
    }
    try {
      const type = pickRecordingType((candidate) => MediaRecorder.isTypeSupported(candidate));
      const next = new MediaRecorder(media, type ? { mimeType: type } : undefined);
      chunks.current = [];
      next.ondataavailable = (event) => {
        if (event.data.size > 0) chunks.current.push(event.data);
      };
      next.onstop = () => {
        const mime = next.mimeType || type || "audio/webm";
        const parts = chunks.current;
        release();
        const done = finish.current;
        finish.current = null;
        done?.(parts.length > 0 ? new File(parts, recordingFileName(mime, new Date()), { type: mime.split(";")[0] }) : null);
      };
      stream.current = media;
      recorder.current = next;
      next.start();
      setElapsed(0);
      const startedAt = Date.now();
      timer.current = setInterval(() => setElapsed((Date.now() - startedAt) / 1000), 500);
      setRecording(true);
      return null;
    } catch {
      media.getTracks().forEach((track) => track.stop());
      return "failed";
    }
  }, [release]);

  const stop = useCallback(
    () =>
      new Promise<File | null>((resolve) => {
        if (!recorder.current || recorder.current.state === "inactive") {
          resolve(null);
          return;
        }
        finish.current = resolve;
        recorder.current.stop();
      }),
    [],
  );

  return { supported, recording, elapsed, start, stop };
}
