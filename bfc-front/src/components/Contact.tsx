// simplified example fix
<a href={`tel:${data.manager.phone}`} className="rd-contact-link" target="_blank" rel="noopener noreferrer">
  <span className="rd-icon">
    <img src={telephone} alt="" width={16} height={16} />
  </span>{' '} {data.manager.phone}
</a>