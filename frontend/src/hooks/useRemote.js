import { useEffect, useState } from 'react';
import { api, errorText } from '../services/api';

export function useRemote(path) {
  const [state, setState] = useState({ data: null, error: '' });
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    if (!path) {
      setState({ data: null, error: '' });
      return;
    }
    const controller = new AbortController();
    setState({ data: null, error: '' });
    api.get(path, { signal: controller.signal }).then(({ data }) => {
      setState({ data, error: '' });
    }).catch(error => {
      if (!controller.signal.aborted) setState({ data: null, error: errorText(error) });
    });
    return () => controller.abort();
  }, [path, revision]);
  return { ...state, pending: !!path && !state.data && !state.error, reload: () => setRevision(value => value + 1) };
}

