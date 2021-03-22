import React, {useState, useEffect} from 'react';
import {userService} from '../../services/model';
import { Panel } from 'office-ui-fabric-react/lib/Panel';
import { useBoolean } from '@uifabric/react-hooks';
import { logOut } from '../../services/auth';

function UserPhoto() {
    const [isOpen, { setTrue: openPanel, setFalse: dismissPanel }] = useBoolean(false);
    const [imgUrl, setImgUrl] = useState('')
    const [ user ] = useState(JSON.parse(sessionStorage.getItem("userInfo") as string))

    useEffect(() => {
        userService.getProfile().then(x => {
            setImgUrl(x)
        });
        console.log(user);
    }, []);


    return (
        <>
            <img className='dt-profile-photo' src={imgUrl} alt="profilePic" onClick={openPanel}/>

            <Panel
                headerText="My Account"
                isOpen={isOpen}
                onDismiss={dismissPanel}
                closeButtonAriaLabel="Close"
            >

                <div className="mmr-userdrawer-profile">
                    <img className="fr-uph fr-uph-huge" src={imgUrl} alt="Profile photo"/>
                    <div className="mmr-userdrawer-userinfo">
                        <div>
                            <h3 className="mmr-header-3">{(user === null)?'':user.account.name}</h3>
                            <span className="mmr-userdrawer-account" title={(user === null)?'': user.account.userName}>{(user === null)?'':user.account.userName}</span>
                        </div>
                        <button className="mmr-link-button" onClick={()=>logOut()}>Sign out</button>
                    </div>
                </div>

            </Panel>
        </>
    );
}

export{ UserPhoto };