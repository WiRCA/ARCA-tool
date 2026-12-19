import { useState } from 'react';
import { message } from '../shared/messages';

interface ClassificationButtonsProps {
    images: string;
    onAdd: () => void;
    onEdit: () => void;
    onRemove: () => void;
}

/** Opens the dialogs for the classifications of the case. */
export function ClassificationButtons({ images, onAdd, onEdit, onRemove }: ClassificationButtonsProps) {
    const [open, setOpen] = useState(false);
    const button = (id: string, label: string, image: string, onClick: () => void) => (
        <button type="button" id={id} title={label} aria-label={label} onClick={onClick}><img src={`${images}/${image}`} alt="" /></button>
    );
    return (
        <div id="tagArea">
            <button type="button" id="tagIcon" title={message('tags.tags')} aria-label={message('tags.tags')} aria-expanded={open} onClick={() => setOpen(!open)}>
                <img src={`${images}/tag.png`} alt="" />
            </button>
            {open && <>
                {button('addTag', message('tags.add'), 'plus.png', onAdd)}
                {button('editTag', message('tags.edit'), 'edit.png', onEdit)}
                {button('removeTag', message('tags.remove'), 'minus.png', onRemove)}
            </>}
        </div>
    );
}
