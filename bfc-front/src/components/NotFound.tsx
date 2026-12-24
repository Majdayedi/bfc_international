import React from 'react';

const NotFound: React.FC = () => {
  return (
    <div style={{textAlign: 'center', marginTop: '50px', fontFamily: 'Inter'}}>
      <h1 style={{fontSize: '64px', color: '#204383'}}>
        404
      </h1>
      <p style={{fontSize: '18px', color: '#666'}}>
        Page not found
      </p>
      <br />
      <a href="/" style={{color: '#204383', textDecoration: 'none'}}>Go to home</a>
    </div>
  );
};

export default NotFound;