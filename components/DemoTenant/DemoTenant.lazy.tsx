import React, { lazy, Suspense } from 'react';

const LazyDemoTenant = lazy(() => import('./DemoTenant'));

const DemoTenant = (props: JSX.IntrinsicAttributes & { children?: React.ReactNode; }) => (
  <Suspense fallback={null}>
    <LazyDemoTenant {...props} />
  </Suspense>
);

export default DemoTenant;
